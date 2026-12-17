# Architecture

Skylin is a server-side UI framework. A screen is a tree of PHP components that renders HTML on the server. The data
and business logic live in a Java process (the Skylin JVM). PHP calls into the JVM over a local socket for every value
it shows.

```
Browser --HTTP--> web server + PHP 8 --Unix socket--> Skylin JVM (Java 25) --JDBC--> database
   |              (skylin-web: components,              AM / View / ViewRow
   |               index.php, rest.php)                 SecurityProvider
   +--WebSocket (proxied to 127.0.0.1:1001)-----------> SocketServer
```

## The parts

| Part | Where | What it is |
|---|---|---|
| `com.distantmelody:skylin` (jar) | `java/src/main/java` | The backend, package `com.distantmelody.framework.skylin`: `Server`, the bridge listener, `AM`, `View`, `ViewRow`, `EditView`, `lov.Lov`, security, services |
| `com.distantmelody:skylin-web` (zip) | `php/` | The frontend: `index.php`, `rest.php`, `restless.php` and the `skylin/` directory (components, bridge client, CSS, JavaScript). Unpacked at the document root |
| Your application | your project | Screen files under `<document root>/applications/` and Java classes (AMs, views, rows) that the JVM loads |

## A request, end to end

1. The browser opens `index.php?<app path>` (for example `/?customers/search/search`). `skylin/InitRequest.php` sets up
   error reporting, the UTF-8 header and the session handler, which keeps the PHP session through the JVM.
2. `index.php` gets or creates the root `Application` in `$_SESSION` and a child application for the path. The first time
   that application renders, it includes `applications/<app path>.php`. That file builds the component tree with `$this`
   as the application. `Application::applicationFile()` accepts only letters, digits, `_` and `/` in the path and
   checks that the resolved file is inside `applications/`; anything else shows "Cannot find application".
3. Each component renders HTML. Values come from Java objects through the `java` proxy class
   (`skylin/bridge/java.php`): a call such as `$row->getValue('name')` is one round trip to the JVM.
4. A click or a changed field is a POST to the component's own PHP file (`skylin/Button.php` with `click=<id>`,
   `skylin/TextField.php` with `change=<id>`, and so on, sent by `skylin/skylin-precontent.js`). The file looks up the
   application and the component by id, runs the handler, and answers with a message list. Before any of that,
   `InitRequest.php` refuses (403) a POST that another origin's page sent (`RequestOrigin`, see below).
5. The browser applies the messages to the page.

The answer to a POST is a list of messages. The framing is `count,len1,len2,...-` followed by the messages. The lengths
are UTF-16 code units, because the browser cuts the messages with `substring` (`Response::browserLength`). The message
types include:

| Message | Effect in the browser |
|---|---|
| `setdiv` | Replace the element with that id by new HTML (what `refresh()` sends) |
| `setattr`, `setprop` | Set an attribute or a DOM property |
| `displaymsg` | Show a message box: `info`, `warn`, `error` or `fatal` (what `AM.info(...)` and friends send). The text is shown as text, a line break starts a new line. While the box is open, a message with the same type and text as one it already lists is left out |
| `reload` | Reload the page (sent when the application id in a request no longer exists) |
| `focus` | Focus an element and scroll it into view |
| `openwindow`, `download`, `seturl`, `settitle`, `scrolltobottom` | Window and page helpers |

## Frontend (PHP)

### The component tree

* A screen is an `Application`, which extends `Group`. Components are added with `add()`. The tree is stored in
  `$_SESSION` and survives between requests, so a handler runs on the same objects the page was built from.
* A component renders in a **context**: an array that holds `application`, `row` (the current data row), `sec` (the
  security context) and every property set with `setProp`. A child inherits the context of its parent. An `Iter` or
  `Table` sets `row` for each row it renders.
* Inside a component, `$this->a()` is the application, `$this->r()` the context row (a `DefaultRow` that answers null
  when there is none), `$this->c('name')` a context value, `$this->s()` the `SecurityContext`, and
  `$this->com('id')` a component of the same application by id.
* Any other property, `$this->name`, is the component of the application with that id, and otherwise a property of the
  first AM (a view of that name). `Component::__get` and `Application::__get` do the lookup.
* The DOM id of a component is `x<applicationId>x<componentId>x<rowLinkId>`. The row link id is a chain of link ids
  joined with `x` when rows are nested. Because `x` is the separator, `setId()` throws on an id that contains `x` or `X`
  (and on `$`).
* `refresh()` renders the component again and sends it as `setdiv`. `refreshInRow($row)` does the same for the copy of
  the component drawn for one row.

### How a component finds its row

* **When it renders.** `renderInContext` takes the parent's context, runs the component's `beforeRenderE`, evaluates
  every `setPropE` of the component and merges the results over it, checks `setRenderedE`, renders, and then runs
  `afterRenderE` if it rendered. The row of the context gives the link id in the element id. A component with
  `setPropE('row', ...)` therefore takes the row that exists at that moment, and so do the children it renders.
* **When a POST arrives.** The receiving PHP file splits the element id on `x` and finds the component by its id. The
  handler then sets the context row to `$this->r()->getView()->getRowByLinkId($linkId)` (`Button::click`,
  `TextField::valueChange`, `Template::event`, `Group::click`, ...). `r()` is the row of the component's last render,
  and `View.getRowByLinkId` follows the link id chain from the root view of that row.
* **Link ids are not reused.** `newRow()` takes the view's next link id, and `clear()` does not reset the counter. An
  element drawn for a row that was removed since finds no row, and the handler runs with the `DefaultRow`.
* **`refresh()` uses the context of the last render.** The id it replaces is built from the row of that render. A
  component with its own `setPropE('row', ...)` evaluates it again and draws the new row, with the new id, in place of
  the old element. A component without one, such as a field inside that container, draws the row of its last render
  again. `refreshInRow($row)` builds the id from the row it is given, so that row must be the one the element was
  drawn for.
* **No row yet.** While a `setPropE('row', ...)` answers null, `r()` returns the `DefaultRow`: link id 0, `getValue`
  answers `''`, and other methods answer null.

### Handlers are code strings

Handlers (`setActionE`, `setRenderedE`, `setValueE`, `setRowsE`, ...) are stored as PHP code strings and run with `eval`,
with `$this` being the component.

* **Why strings.** The tree is serialized into the session, and PHP closures cannot be serialized
  (`serialize()` throws "Serialization of 'Closure' is not allowed").
* **A closure is accepted and turned into a string.** Every setter whose name ends in `E` takes a string or a closure.
  `Expression::toExpression()` (`skylin/Expression.php`) reads the closure's body from the source file with
  `PhpToken` and stores that text. It refuses a closure that would mean something else once it is a string: one with
  parameters, `use (...)`, static variables, `fn` arrow functions, nested closures or functions, magic constants such as
  `__DIR__`, variable variables, a variable read before the closure assigns it, two closures on one line, and code that
  has no source file (eval'd code, first-class callables). Allowed: `$this`, superglobals, and variables the closure
  assigns itself. `php/tests/expression.php` has the rules as tests.
* **Handler strings are static.** Build them only from developer-defined text. Data reaches a handler when it runs,
  through `$this->r()`, `$this->c(...)` and the security context. See
  [building-a-screen.md](building-a-screen.md#handlers).

### Applications inside applications

* `$this->newChildApplication('customers/detail/detail')` creates a child application. The screen file is included
  when the child first renders, so properties set right after creating it (`$child->setProp('customerId', $id)`) are
  visible to the file as `$this->c('customerId')`.
* A child is placed like any component: added to a `Group`, or given to `TabStrip::setTab($heading, $child)`.
* `$child->push($this->a())` puts a child **on top of** the application that called it. The application below is
  not drawn while something is on top of it and keeps its state. `pop()` on the top application draws the one below
  again and destroys itself.
* Several instances of the same screen can be open at once. Each instance keeps the screen code and the Java classes it
  was created with (see "Class loading and hot reload" below).

## Backend (Java)

* **`AM` (application module).** One per screen (or per part of a screen). It owns views, created in its constructor
  with `new SomeView(this)`. PHP attaches it with `$this->addAM('am', 'com.example.app.web.customers.search.am.SearchAM', 'main')`.
  The third argument is a datasource name; `setDataSource` then generates the column metadata of every view
  (`genColumns`) and calls each view's `init()`, then the AM's `init()`. `Application::create` calls `finalInit()` on
  every AM of the screen once the screen file has run; an AM without a screen gets it at the end of `setDataSource`.
* **`View`.** A list of rows. Either a SQL query with named binds (`setQuery`) or columns declared in code
  (`setColumnNames`, `setColumnTypes`). The name of a view is its class's simple name.
* **`ViewRow`.** One row. `getValue(col)` and `setValue(col, value)`. Subclasses add behaviour and validation
  (`validate`).
* **`EditView` / `EditViewRow`.** A view that records changed rows and has view, add and edit modes.
* **`lov.Lov`.** A view that drives a drop-down (`ChoiceLov`) or a popup list (`SearchLov`).
* **`SecurityContext` and `SecurityProvider`.** Login and roles. Providers are listed in `SECURITY_PROVIDERS`.
* **Datasources.** Pools registered at startup from `datasource.json` or from code (`Server.addDataSource`), looked up
  through JNDI as `java:comp/env/jdbc/<name>`.

### Class loading and hot reload

* Classes whose names start with an entry of `APPLICATION_PACKAGES` are loaded by `SkylinClassLoader` from
  `bin/<package path>/<Class>.class` under the JVM working directory, not from the classpath.
* `AMContainer.load(className)` keeps the loader that defined an AM. When a screen adds an AM, the container checks the
  `.class` files that loader read. If one is newer, a new loader defines the classes again for the new instance.
  Instances created earlier keep the classes they were created with.
* **One loader per AM class.** The container keeps a loader for each AM class name, and that loader defines every
  application class the AM reaches itself, without asking another AM's loader. Two AM classes that use the same
  helper class each have their own copy of it: its static fields are separate, and an object made under one AM is not
  an instance of the class as the other AM sees it (a cast fails with `ClassCastException`). Instances of the same AM
  class share one loader until its classes change.
* **Put static state in a package outside `APPLICATION_PACKAGES`.** A class whose static methods use static fields
  (a cache, a counter, a registry) is loaded once by the JVM's own class loader from the classpath, and every AM sees
  the same fields. Such a class does not hot-reload: a change to it needs a JVM restart. It must not use classes under
  `APPLICATION_PACKAGES`, because from the classpath it would get copies other than the ones the AMs use; pass it
  plain Java types instead. State that must outlive a restart belongs in the database.
* Services called through `rest.php` / `restless.php` follow the same rule (`ServiceContainer`, `ServiceClassLoader`).
* Classes named in `SECURITY_PROVIDERS`, `STARTUP_THREAD` and `CONFIG_CLASS` are loaded with `Class.forName` from the
  classpath. A change to them needs a JVM restart.
* A screen file is included once per application instance, the first time it renders. Editing a screen file affects
  the next instance, not the ones already open.

## Calls across the bridge

PHP holds Java objects as `java` proxies. A method call on a proxy sends the object id, the method name and the
arguments to the JVM, which runs the method and returns the result.

**Java to PHP:**

| Java value | PHP value |
|---|---|
| `String` | string |
| `Integer` | int |
| `Double`, `Float`, `BigDecimal` | float (`floatval`, 64-bit) |
| `Boolean` | bool |
| array or `Iterable` | PHP array of converted values |
| `null` | null |
| anything else (`Long`, `Timestamp`, a view, a row, ...) | a `java` proxy |

**PHP to Java:**

| PHP value | Java value |
|---|---|
| string | `String` |
| int | `Integer` |
| float | `BigDecimal` |
| bool | `Boolean` |
| array | `Object[]`; an array of only ints becomes `int[]`, of only bools `boolean[]` |
| `java` proxy | the object |
| null, `DefaultRow` | `null` |

**Method lookup** (`BridgeSession.callMethod`): a public method with that name and argument count whose parameter types
accept the arguments (with boxing between `int`/`Integer`, `boolean`/`Boolean`, `double`, and `int` to `long`). When
several match, the last one found wins. Varargs are not supported. When nothing matches, the JVM calls the object's
`handleVirtualMethodCall`. When that does not answer either, it logs `could not find method '<name>'` and returns null.

**Short forms.** `$proxy->name` (property read) is a call to the method `name` with no arguments, and falls back to
`handleVirtualMethodCall` the same way:

* `AM.handleVirtualMethodCall` returns the view with that name, so `$this->a()->getAM()->CustomerList` is the view.
* `View.handleVirtualMethodCall` returns a column of the current row, or of row `n` when one argument is passed.
* `ViewRow` returns a column of that row.
* `role()->SOME_ROLE` (`QuickRoleLookup`) answers `userInRole("SOME_ROLE")`.

On the PHP side, `Component::__get($name)` and `Application::__get($name)` forward to the application's first AM, so
`$this->CustomerList` in a handler is the view `CustomerList` of the first AM. `Application::__call` first looks for a
function registered with `register()`, then forwards to the first AM.

## Bridge transport and protocol

* **Unix domain socket on every OS**, including Windows 10 and later. Java side: the JDK's own Unix domain sockets (`BridgeListener`). PHP side:
  `socket_create(AF_UNIX)` from the `sockets` extension (`skylin/bridge/BridgeConnection.php`).
* **The path is fixed, with no configuration.** It is derived from the OS in `BridgeListener.bridgeSocketPath` (Java) and
  `skylinBridgeSocketPath()` (PHP):

  | OS | Socket file |
  |---|---|
  | Windows | `C:\ProgramData\skylin\bridge.sock` |
  | macOS | `/tmp/skylin/bridge.sock` |
  | Linux and anything else | `/run/skylin/bridge.sock` |

  The JVM creates the directory if it is missing, deletes a stale socket file at start, and removes the file at shutdown
  (a killed JVM leaves it behind, which is why it is deleted at start). The path must fit AF_UNIX (107 bytes).
* **TCP fallback.** Only when AF_UNIX is not supported: `127.0.0.1:1400` with `TCP_NODELAY`. Each side probes for AF_UNIX
  support on its own (opening an AF_UNIX channel in Java, creating an AF_UNIX socket in PHP).
* **Idle connections.** A connection that waits 10 seconds for PHP's next frame is closed. A JDK channel has no read
  timeout, so each read notes its deadline and one watchdog thread for the whole JVM closes, every 100 ms, a channel
  whose read is past it (`BridgeChannel`). That takes no file descriptor per connection and wakes no other thread per
  read.
* **Accepting.** Every connection gets its own platform thread. A virtual thread starts faster, but every wait for
  PHP's next frame then parks it and a JDK poller thread has to wake it: on JDK 25 that made each bridge call about
  twice as slow (15 µs to 32 µs on Windows, more on Linux), while Linux starts platform threads cheaply. When the JVM cannot accept a connection (it has as many files
  open as the OS allows) or the OS refuses a thread for it, the listener closes that connection, logs it once, pauses
  100 ms before the next one and logs again when it takes connections again. The PHP request of a refused connection
  fails; the listener keeps running.
* **Request (PHP to JVM):** 7 ASCII decimal digits `N`, then `N` bytes: `<command>[,<arguments>]`. Lengths inside the
  arguments are byte lengths of UTF-8 text. A request over 1 MB is written to a temporary file and sent as `e,<path>`.
* **Reply (JVM to PHP):** 7 ASCII hex digits `M`, then `M` bytes: a type character and the reply. Type `3` is the reply
  itself. Type `4` is the path of a file that holds a reply over 1 MB (only when `UPLOAD_TMP` is set).
* **Callbacks.** While a call runs, the JVM can ask PHP to run code for an application (`1<appId>,<code>`, used by
  `AM.eval`). PHP runs it on a new bridge connection and the call continues. The JVM does not wait for the result of
  that eval. A failure in it is written to the PHP error log and to SLF4J, and the Java call does not see the exception.
  Outside a call, `AM.eval` posts to `skylin/websocket/BackendEval.php` instead. That file runs the code only for a
  loopback caller whose body starts with the JVM's token, which it checks with command `g,<token>` (reply `true` or
  `false`) before it opens a session.
* **Bytes, not characters.** Java reads a frame as `byte[]` (`ByteReader`) and decodes UTF-8 once at each leaf value.
  Replies are encoded once (`ByteWriter`). Session data is kept as bytes.
* An idle connection is closed after 10 seconds.

## Sessions

* `BridgeSessionHandler` (PHP, `skylin/bridge/BridgeSessionHandler.php`) is PHP's session handler. It sends session
  open, read, write, close, destroy and gc to the JVM (bridge command `b`). `BridgeSessionHandler::install()` sets it,
  turns on `session.use_strict_mode`, makes the session cookie HttpOnly, and makes it SameSite=Lax unless php.ini sets
  `session.cookie_samesite`.
* The JVM writes the serialized session to `sess1_<session id>` in PHP's `session.save_path`. The JVM user therefore
  needs write access to that directory.
* A session id is 22 to 128 letters, digits and `-`. The id comes from the browser's cookie and becomes part of that
  file name, so PHP (`BridgeSessionHandler::isValidId`) and the JVM (`BridgeSession.isValidId`) both refuse anything
  else: no session command and no session bind (command `8`, reply `e`) runs with it, and the JVM also refuses a file
  that would not be directly inside the save path.
* Strict mode: PHP asks `validateId` about the cookie's id, which is true only for a valid id whose session the JVM
  holds or has a file of (command `b,7,<id>`). Any other id is replaced with a new one from `create_sid`: 32 hex digits
  (128 random bits), whatever `session.sid_length` says. PHP opens the session before it checks the id, so open sends
  an empty id when the cookie's id is not valid; the JVM still learns the save path from it. A component request with
  an id renewed less than 30 seconds ago never gets that far: `java.php` refuses it first (see the renewal below).
* One request per session runs at a time: open waits for a per-session lock that close releases. Two requests of the
  same session that arrive together run one after the other, in no guaranteed order.
* Java objects (AMs, views, rows) live in JVM memory, in a `BridgeSession` per PHP session id. When the JVM restarts,
  every browser session starts empty, under a new session id: the next page load builds the screens again, and a POST
  answers with a page reload.
* The JVM ends sessions (`SessionExpiry`), not PHP's gc, which does nothing. Each session has a last-use time
  (`lastActivity`) that every request (bind, open, the end of the request) and every WebSocket message from its pages
  sets, except `CONNECTED` and the replies to the server's ping every 10 seconds, which the framework sends by itself.
  Those set `lastPing` instead: a page is open, which `hasOpenSocket()` also tells, but nobody used it. Every minute
  `ContinuousLogic` ends the sessions unused for longer than `SESSION_TIMEOUT_MINUTES` (default 720): it closes their
  WebSockets, drops them from memory and deletes their file. A page left open reconnects, is told to reload
  (`FORCE_REFRESH`) and starts a new session. A session a request holds is left for the next minute; one that a
  request touched while the sweep waited is kept. The sweep also deletes session files older than a minute that have
  no session, for example after a restart.
* Only the session bind of `java.php` (command `8`, after strict mode accepted or made the id) creates a session.
  At `SESSION_MAX` (default 10000) it first ends the sessions over the timeout, then the one unused longest with no
  WebSocket open; when every session has one, it replies `f` and `java.php` answers 503. `restless.php` binds the
  cookie's session only when the JVM holds it (command `h`) and never creates one.
* `BridgeSession.renewId()` gives a session a new id at the end of the request, for example after a login (session
  fixation). PHP's `session_regenerate_id` cannot: with `true` it destroys the session under the request, which also
  waits forever for the lock the request holds, and with `false` it moves the data to an id the JVM does not know.
  Instead, when PHP closes the session (`session_write_close` in `Response::send`), the JVM answers close with `renew`
  in place of `true`. Before the response goes out, `BridgeSessionHandler::renewIdIfAsked()` sends command `i`: the JVM
  takes the session's lock, moves the session in `BridgeSession.sessions` and its `sess1_` file to a new id of 32 hex
  digits, and answers it. PHP then takes the id with `session_id()` and sets the session cookie with `setcookie()`,
  with the settings of `session_get_cookie_params()`, in place of a session cookie set earlier in the request. It does
  not start the session again under the new id: that would unserialize it a second time, and every component it
  replaced would unset itself from the new `$_SESSION['COMPONANTS']` (`Component::__destruct`), which PHP would write.
* After a renewal the session keeps its objects, and the old id is unknown: it reaches nothing. For 30 seconds
  (`SessionExpiry.RENEWED_ID_MILLIS`) the JVM still knows that it was renewed (`SessionExpiry.isRenewedId`), for the
  requests the browser sent with it before the response with the new cookie arrived. `java.php` asks about the
  cookie's id before `session_start()` (command `b,8,<id>`): a component request (POST) with a renewed id gets an
  empty response (`0-`) and exits, with no session and no cookie, so it does nothing and the new cookie on its way to
  the browser is not replaced by one of a new, empty session. The click is lost; the user clicks again. A page load
  with a renewed id still starts a new session. The JVM forgets renewed ids after the 30 seconds (`SessionExpiry.sweep`).
  A request that cannot set a cookie leaves the renewal for the next component request: `BackendEval.php` (`AM.eval`,
  which defines `SKYLIN_BACKEND_EVAL`), a page load, which closes the session after its output, and pure WebSocket
  messages.
* A renewal drops the session's WebSockets. Every connection opened with the old id could belong to whoever knew that
  id (a fixed session), so the renewal closes the registered ones, and `SocketServer` closes any other connection whose
  handshake id is no longer its session's id at its next message, before the message is used. Neither is told to
  reload: the page's script reconnects a second later with the browser's cookie, by then normally the new one. Server
  pushes in that second are lost. A page that reconnects before the response with the new cookie arrived names a
  renewed id, and is closed without a word again; it tries every second until the cookie arrives. Only when the id is
  no longer known as renewed (the browser never got the new cookie) is it told to reload (`FORCE_REFRESH`), as after
  an expired session, and the reload starts a new session. Renewing an id is therefore for security points such as a
  login or a logout, not for anything else.

## Requests from other origins

* A component POST acts on the session cookie alone. SameSite=Lax keeps the cookie off a POST from another site, but
  every subdomain of the same registrable domain is the same site: a page on `www.example.com` still posts to
  `app.example.com` with the user's cookie.
* `RequestOrigin::enforce()` (`skylin/RequestOrigin.php`) refuses such a POST with 403, before a session is opened.
  `InitRequest.php` calls it, so it covers every component endpoint and `index.php`, and `restless.php` calls it too.
  `rest.php` has no session and is not checked.
* The browser's `Sec-Fetch-Site` header decides: only `same-origin` passes, so `same-site`, `cross-site` and `none` are
  refused. A browser that does not send it is judged by `Origin`: its host must be the request's `Host` (host names
  only, case-insensitive; behind a TLS proxy the scheme differs). A POST with neither header is refused: every current
  browser sends at least `Origin`. The JVM's call to `BackendEval.php` sends `Sec-Fetch-Site: same-origin`, and any
  other caller outside the browser must send one of the two as well.
* GET is not checked: it is a page load or a download, never a component action.
* A page cannot set either header, but a proxy can drop or change them. The proxies in front of PHP must pass
  `Sec-Fetch-Site` and `Origin`, and pass `Host` as the browser sent it; otherwise every POST from a browser without
  `Sec-Fetch-Site` is refused. Each refusal is logged to PHP's error log with the URI and the three header values.
* The JVM refuses a WebSocket handshake from another origin's page by the same rule (see the next section).

## WebSocket

* The JVM runs a WebSocket server on port 1001 (`SocketServer`, Java-WebSocket) with address reuse, so a restart can
  listen while connections from the previous process are still closing. The startup probe binds the same way and, if
  the port still cannot be taken, retries every 20 seconds.
* The browser connects to the page's own host and port (`wss://` on an HTTPS page), at the page path followed by
  `SessionSocket`, so the socket is always on the page's origin. For a page at `/` that is `/SessionSocket`, which the web server proxies to
  `ws://127.0.0.1:1001/SessionSocket`.
* Uses: server push from an AM (`AM.eval` outside a request, `channelMessage`), messages between a template and its
  AM or row, a ping that shows the page is open (it does not keep the session), and `FORCE_REFRESH`, which reloads the page. Screens that do not push work
  without it.
* A connection belongs to the session of the `PHPSESSID` cookie its handshake carries, and keeps that session and the
  cookie's id. A message is used only while the session is live and still has that id: an ended session's page is told
  to reload, and a connection opened with an id the session no longer has (`BridgeSession.renewId`) is closed without a
  word. A handshake with an id renewed less than 30 seconds ago is closed without a word too. The browser's messages name no session: `CONNECTED,<app id>`, `PING,<app id>`, `AM,<channel>,<message>` (`wsChannelMessage`), and for
  `wsChannelBinaryMessage` one byte with the header's length, the header `AM,<channel>`, then the bytes. The AM sends
  `custom,<channel>,<message>`, or binary with the header `<channel>`.
* `<channel>` is a template's channel (`TemplateChannel`, the template's `<skylin_channel>` binding):
  `<AM id>x<application id>x<template id>`, or on a row
  `<AM id>x<application id>x<template id>x<root view index>x<row link id>`. The AM is the template's AM without a
  row and the row's AM on one; its id is its object id. The application id is the template's application, because
  template ids are unique only within one. The root view index is the position of the row's root view among its AM's
  views.
* The server resolves a channel without a row to `AM.receiveChannelMessage(message, templateId, null)`, and one on a
  row to `ViewRow.receiveChannelMessage(message, templateId)`, which passes it to the row's AM unless the row class
  overrides it. The handlers do not get the application id. An AM's `channelMessage` builds the channel with its own
  application id; only the `<skylin_channel>` binding passes the template's application in, because on a row it
  asks the row's AM. It drops a channel that is malformed, or names an application without
  a row that its AM does not belong to (logged as a warning, without the content), and a row that is gone (debug).
  A channel whose AM is not an AM of the session gets `FORCE_REFRESH`. These messages run outside the session lock.
* A connection whose cookie names no session in this JVM is sent `FORCE_REFRESH` and closed. After a JVM restart that
  reloads the page, which creates the session again and reconnects.
* The cookie alone identifies the browser, so the server refuses a handshake that another origin's page sent, before
  the connection opens (`SocketServer.onWebsocketHandshakeReceivedAsServer`), as `RequestOrigin` refuses such a POST:
  a page on a sibling subdomain is the same site, so SameSite=Lax still sends it the cookie.
  * The browser's `Sec-Fetch-Site` decides: only `same-origin` passes. A browser that does not send it is judged by
    `Origin`: its host must be the host the browser connected to, `Host` or an entry of `X-Forwarded-Host` (host names
    only, case-insensitive; behind a TLS proxy the scheme differs). Apache's `ProxyPass` replaces `Host` with
    `127.0.0.1:1001` and puts the host it received in `X-Forwarded-Host`.
  * A handshake with neither `Sec-Fetch-Site` nor `Origin` is refused, as such a POST is.
  * A refused handshake gets no connection, and the JVM logs a warning with the four header values. The proxies in
    front of the JVM must pass `Origin` and `Sec-Fetch-Site`, and pass the browser's host in `Host` or
    `X-Forwarded-Host`.
  * Keep the session cookie SameSite Lax or Strict all the same: the check relies on the browser's headers, and
    SameSite keeps the cookie off another site's handshake even without them.
* A message over `WEB_SOCKET_MAX_MESSAGE_SIZE` (default 1 MB) closes that connection with code 1009. The server checks
  the length a frame declares before it allocates the buffer, so a frame header that claims gigabytes costs nothing.
* The server does not limit connections per address. Behind the proxy every connection comes from `127.0.0.1`, so limit
  them at the edge (for example nginx `limit_conn`, or a WAF).

## Services: `rest.php` and `restless.php`

* `rest.php?<fully.qualified.ServletClass>` calls a class that extends `jakarta.servlet.http.HttpServlet` in the JVM
  (bridge command `9`). The HTTP method, the `Authorization` header and the request body reach the servlet; the body is
  its input stream. Text after a second `?` in the URL is passed as the input when the request has no body (that is how
  `SessionBlob` receives its id). Response headers and body come back to the caller. There is no PHP session.
* `ServiceContainer` creates only a subclass of `HttpServlet`. Any other class named in the URL is refused after it is
  loaded and before its static initializer or constructor runs. The call fails, and the JVM logs one error line:
  `Cannot find servlet <name>`, or `Cannot call <name>: it is not a servlet (does not extend HttpServlet)`.
* `restless.php` does the same, and also attaches the caller's Skylin session (from the `PHPSESSID` cookie) as the
  request attribute `BRIDGE_SESSION`. Because it acts as the caller's session, it refuses a POST from another origin
  the way component POSTs do (`RequestOrigin`). Without the cookie of a session the JVM holds, it attaches none
  (`BRIDGE_SESSION` is null) and creates none.
* Built-in services (`com.distantmelody.framework.skylin.services.builtin`): `SessionBlob` (downloads, used by
  `SkylinBlob.getUrl()`; a link is single-use and expires after 10 seconds), `FileUpload` and `MessageAM`.
* `MessageAM` (`messageChannel(channel, message)` in the page's JavaScript, the body
  `{"channel":"<channel>","message":<json>}`) passes the message to `receiveChannelMessage` of the template's row, or
  of its AM without a row, in the caller's own session, through `restless.php`, and answers with what that returns.
  It resolves the channel as the WebSocket does. A caller outside the browser sends the session as the `PHPSESSID` cookie, and `Sec-Fetch-Site: same-origin` (or an `Origin` of the request's host) so that `RequestOrigin` lets the POST through. A body that is not a
  message, or a channel that does not resolve, is logged and gets an empty answer.
* `FileUpload` (`restless.php`, the file as the body, the `Authorization` header
  `<view id>_<token>_<file name>` with the file name URL-encoded) adds a row with the file name and the file to a view
  of the caller's own session. The view only takes uploads that a `FileArea` opened: each time the area renders,
  `View.allowFileUpload(owner, nameColumn, blobColumn)` records a grant of those two columns with a new random 256-bit
  token, replacing the grant the same area (`owner`, its element id) had before, and the area writes the token into the
  page. `revokeFileUpload(owner)` withdraws it when the area draws another view or no view, or renders while it is not
  editable (`setEditableE`) or not rendered (`setRenderedE`). `FileUpload` compares the token in
  constant time and fills the two columns of the matching grant, so the request cannot choose columns. A malformed
  header, an id that is not a view of that session, or a token that is not a current grant of that view is logged and
  ignored, before any row is made. A stored file is answered with the body `stored` and a refused one with an empty
  body (a service cannot set the HTTP status through the bridge); the worker stops at the first file that is not
  stored. `FileArea` calls it from `skylin/file-upload-worker.js`, one file at a time; the encoding keeps names
  outside ISO-8859-1 valid in an HTTP header and keeps a `,` or `?` in a name from splitting the bridge command.

## Text encoding

* UTF-8 end to end: `InitRequest.php` sends `Content-Type: text/html; charset=UTF-8`, the page has
  `<meta charset="utf-8">`, the bridge carries UTF-8 with byte lengths, and Java decodes with
  `StandardCharsets.UTF_8` (never the platform default).
* The browser response counts UTF-16 code units. `Response.php` makes the text valid UTF-8 first (`mb_scrub`), so the
  `mbstring` extension is required.
* What a database can store is up to the database and its column character sets.

## Tests

* `java/src/test` (run by `mvn test`): the bridge wire format with 1 to 4 byte characters, split writes, two frames in one
  write, frames over 1 MB, binary session data, over TCP and over a Unix socket.
* `php/tests/expression.php`, `php/tests/response-framing.php` and `php/tests/application-name.php` need only PHP (with
  `mbstring` and `tokenizer`): `php php/tests/expression.php`.
* `php/tests/session-renew.php` checks the session id renewal and the cookie it sets with a stub for the JVM. It runs
  itself again with the `php-cgi` next to `php`, because the CLI keeps no response headers.
* `php/tests/bridge-roundtrip.php` needs a running JVM and goes through the real PHP bridge code.
