# Framework notes

Behaviour that is easy to get wrong, known limits, and what changed compared with the original Skylin. Each item was
checked against the code in this repository.

## Behaviour to know

### Handlers and components

* **Handlers are static code strings.** See [building-a-screen.md](building-a-screen.md#handlers) for the rules and
  for what a closure may contain.
* **Setters without `E` take a value, never code.** Text setters (`Button::setText`, `setImage`, `setImageRel`,
  `Component::setTitle`, `SearchLov::setTextStyle`, `Image::setSourceRel`, `IFrame::setUrl`) keep the text as it is,
  `$`, quotes and backslashes included. Flag setters (`setRendered`, `TextField::setEditable`, `FileArea::setEditable`,
  `File::setUploadRendered`, `File::setDownloadRendered`, `Splitter::setClosed`,
  `Table::setEnableUserRowSelection`, `SearchLov::setInListValidation`) take `true`, `false`, `'true'`, `'false'`,
  `1` or `0` and throw on anything else; `TextField::setMinDec` takes a whole number. Code goes to the `E` variant.
  The `IFrame` constructor takes an expression, like `setUrlE`.
* **`TextField::setValue` and `setValueE` make the field read-only** (editable expression `return false;`).
  `setValueE` also replaces the type expression. A link that is not editable renders disabled and ignores clicks.
* **Escaped by default:** `TextField` and `Date` values, `Label` and `Button` text, `Group::setText` headings and
  `Template` string bindings, each with `noEscape()` (on a template, `noEscape('name', ...)` for some bindings).
  A template string that goes into a `<script>` already encoded (`json_encode`) needs `noEscape` for its name.
  Not escaped: style expressions, which are CSS written by the developer.
* **`setTitle` and `setTitleE` are drawn by `Button` and `Image` only.** Every component has them, but only those two
  write the `title` attribute; on a `TextField`, `Label` or `Group` the text is not shown. A read-only `TextField`
  shows its whole text in a tooltip when it is clipped, without a title.
* **Component ids** must not contain `x`, `X` or `$`; `setId` throws.
* **`com('id')` finds a component once it has been rendered** (components register with their application when they
  first render), and only within the same application. `$this->id` is the same lookup.
* **A component id hides a view of the same name.** `$this->name` returns the component with that id when there is one
  and asks the first AM only otherwise. Reach the view through `$this->getAM()->name`.
* **`Group::add(&$com)` takes its argument by reference.** `add(new X())` works and raises a notice that the framework's
  error level hides.
* **`Grid(x, y)`** renders exactly `x * y` cells. Fewer children leave empty cells; extra children are not rendered.
* **`Table::setPageSize` defaults to 0, every row on one page.** Paging counts the root rows; the expanded child rows of
  a root row on the page come with it.
* **Row and cell styles.** `setRowStyleE` runs with the row as the context row and writes an inline `style` on the row
  element (on both halves of a frozen table), and again on the old and the new row when the selection changes. The
  selected and hover colours are classes on that element, so a `background` in the row style hides them. The context
  has no row number: alternate colours from a value of the row, such as `row_number() over (...)` in the query.
  `setCellStyleE` runs once per cell with the row and the column key (`$this->c('col')`) and styles the cell element.
* **The two halves of a frozen table lay out their rows separately.** A cell whose text wraps makes its row taller in
  its own half only, and the rows of the halves no longer line up. Keep the cells of a frozen table to one line, or give
  them a fixed height in both halves.
* **Tree rows use the table's columns.** A row class that overrides `getTreeLinkedRows($layoutName)` gets the toggle
  and an indent of 20 pixels per level in the first column, and `isTreeExpandable` asks it for every row at every
  render. Every level is drawn with the same columns: `setName` names the layout for the root rows only, and child rows
  are always asked for `"unnamed"`. A level with columns of its own goes in one child row that holds a `Table` (see
  [building-a-screen.md](building-a-screen.md#rows-that-open-into-rows-tree-rows)).
* **A `Table` inside a table row is one component.** It is drawn once per row, but its page, its sort and what its own
  `refresh()` draws belong to the copy it drew last: a click on the sort or the paging of one copy sorts or pages the
  view of the copy drawn last. Give such a table no page size and no sortable columns, and refresh the outer table.
* **An `Iter` or a `Group` with `noTag()`** has no element of its own. `refresh()` on it has nothing to replace;
  refresh its parent.
* **`Template` renders every `setCom` component** each time it renders, whatever the HTML around the binding point
  hides. To hold the whole template back (a dialog before it opens), put `setRenderedE` on the template, not on its
  components.
* **`ModalPanel::setStyle`** goes on the inner div and overrides the `.sky-modalDialog > div` rule of `skylin.css` (400px,
  margin, padding, white).
* **`ModalPanel::open` leaves other panels open.** Every panel is `position: fixed` at `z-index: 9998`, so of two open
  panels the one later in the page is on top, and each adds its own dimming. Close the first panel, or place a
  confirmation panel after the panels it confirms.
* **An editable `ChoiceLov` has an empty option only while its value matches none of its rows.** Once a row is chosen
  the empty option is gone, so the user cannot go back to no value. A choice that means "all" or "none" is a row of the
  list, such as `select '0' as status, 'All' as status_desc union all select ...`.
* **`Date` cannot limit or mark days.** The page script creates the calendar (Vanilla Calendar Pro) without `dateMax`,
  disabled or marked dates, and the component has no setting for them; it goes back to 1900. Check a range on the
  server.
* **`File` takes uploads into an updateable column only.** `new File('blobCol', 'nameCol')` draws its upload button
  disabled, and refuses an upload, while the row says the blob column is not updateable (left out of
  `setEditableColumns`, `setReadOnly`, view mode). The name column is written either way.
* **Download file names are not escaped.** `SkylinBlob.getUrl($name)` puts the name into
  `Content-Disposition: attachment; filename="..."` as it is; keep `"` and line breaks out of it.
* **Pages render in standards mode (since 1.3.0).** `index.php` writes `<!DOCTYPE html>`; before 1.3.0 pages were in
  quirks mode. Two things differ for an application's CSS:
  * A percentage height counts only from a parent that has a height. `skylin.css` gives `html`, `body`, the root div of
    the applications that make up the page (class `sky-page`: the root application, the one it shows and one pushed
    on top of either) and both sides of a `Splitter` (class `sky-splitter-pane`) `height: 100%`, so a screen fills them with
    `height: 100%` as before. A container of the application's own between them needs a height too.
  * A line is at least as high as its container's line-height, also when it holds only fields, buttons or images. The
    components set no font size of their own (since 1.3.0; before, text was 0.7em of its container), so a line of
    fields or text is as high as its container's line. A multi-line field alone on a line leaves room under it for
    descenders (give it `display: block`), links with a smaller font than the bar they sit in sit lower (give the bar
    their font size), and an image alone in a cell is a few pixels higher than in quirks mode. An inline-block that
    clips its overflow stands on the baseline with its bottom edge and leaves room for descenders under it as well;
    `skylin.css` gives `sky-LinkTextField` `vertical-align: middle` for that (since 1.3.1), so an application's own
    inline-blocks with `overflow: hidden` need the same. The expand arrow of a tree row (`sky-table-row_toggle`) has
    `line-height: 0` and an `Image` `vertical-align: middle` (both since 1.3.1), so neither makes its line higher than
    the text or sits above the middle of a table row.
  * Class selectors are case-sensitive, where quirks mode ignored their case. A rule for a component's class has to
    spell it as the markup does: `skylin.css` had `.dateContainer` for the `DateContainer` (now `sky-DateContainer`)
    that `Date` renders, so its calendar button was placed against a container further up the page (fixed in 1.3.1). The calendar button and the
    search LOV button are centred on the field, whatever its height (since 1.3.1; before, 2px from its top).
  * The list of a search LOV has one-pixel lines, and a column's display width includes its lines, so the list is as
    wide as its columns (since 1.3.1). Before, each cell had its own border, which doubled the lines between cells and
    made the list wider than its columns, so a search LOV exactly as wide as them cut off its right edge. Its filter
    fields have `box-sizing: border-box` and end where the list does (before, their padding and border made them
    stick out to the right).
  * A table's rows (`sky-table-col`) are a block as wide as the rows (`width: fit-content`; since 1.3.2). They were an
    inline-block, whose text line is a line high even without rows, so an empty table had an empty strip under its
    heading.

  `document.documentElement.clientHeight` is now the height of the window; `skylin-precontent.js` reads either through
  `document.compatMode`.
* **`skylin.css` is functional and plain (since 1.3.0).** Every rule is in `:where()`, so any rule of the application
  wins over it, whatever its selector. Text takes its container's font size: `body` is `0.7rem`, and one `font-size` on
  a container sizes every component in it, fields and buttons included. Colours, gradients, rounded corners and fixed
  heights moved to `skylin-classic.css`, which Skylin does not load. An application sets either it
  (`setCss('skylin/skylin-classic.css')`, the look from before 1.3.0) or a stylesheet of its own. Text at the top level
  of a page has the size it had before; text inside a container that set its own em size (the old ModalPanel was 0.8em)
  is somewhat larger.
* **Every class Skylin renders or sets starts with `sky-` (since 1.4.0).** A page that brings in a library's markup and
  stylesheet (in a `Template`, for example) no longer shares class names with Skylin. Before, a library rule for
  `.container`, `.col`, `.label` or `.button` also styled Skylin's components, and an element of the library with a
  class such as `button`, `image`, `check` or `tab` got Skylin's event handlers (a click on a library `.button` posted
  to `Button.php`). The names are otherwise the same: `TextField` is `sky-TextField`, `table-row_selected` is
  `sky-table-row_selected`, `modalDialog-open` is `sky-modalDialog-open`, and the cursor class on `body` during a
  request is `sky-wait`. The two classes that had a prefix of their own have the new one instead: `skylin-page` is
  `sky-page` and `skylin-table` is `sky-table`, and the OK button of the message dialog is `sky-message_ok_button`
  (was `sk_message_ok_button`). Element ids (`sk_message`, the component ids) and attributes (`sk_type`, `data-*`)
  are unchanged. An application's stylesheet and page scripts that name Skylin's classes put `sky-` in front of
  them; classes the application adds with `addClass` are its own and keep their names.
* **`TabStrip` identifies tabs by heading.** Two screens opened with the same heading share one tab: the second replaces
  the first. `setCloseable($heading, $closeable)` looks the tab up by position as if it were the sequence number, so call
  it right after `setTab`, before any tab has been closed. `setTabRenderedE` and `setTabEditableE` find the tab by
  heading.
* **A render of a `FileArea` stops its uploads in progress.** Each render replaces the area's upload token, so files
  still waiting to be sent from before the render are refused (F5, a refresh of the area or of anything around it).
  Refresh the component that lists the files, not the area.
* **A `FileArea` that is not editable or not rendered withdraws its token when it renders.** One inside a container
  that is hidden is not rendered at all, so it keeps the token of its last render until it renders again.
* **A tab hidden with `setTabRenderedE`** is left out when the whole strip renders, and `changeTab` and `closeTab` ignore
  it. A tab added with `setTab` is drawn at once without that check, and a hidden tab that is the current one leaves no
  tab selected. `changeTab` also ignores a disabled tab (`setTabEditableE`); a disabled tab keeps its close button, so
  `closeTab` still closes it. `removeTabBySeq` closes any tab, for the screen's own use.
* **`getTopApplication()` compares applications with `==`**, which compares the objects property by property through the
  whole tree. Pass the application you need in a context property instead.
* **Page title, icon, stylesheet and head** (`setTitle`, `setIcon`, `setCss`, `setHead` on an application) are taken from
  the first application that renders on the page, normally the screen the URL opens.
* **A plain page reload keeps the screen in the session.** `index.php?<path>!` builds it again from the file.
* **`Template`** has no `add()`. The HTML file is read when the template is created, binding points are replaced with
  `str_replace`, and nothing is escaped. The template adds no id to its root element.
* **`ModalPanel`** renders closed after a refresh, unless `open()` follows the refresh.
* **Permission checks run on the server.** A component handler does nothing for a component that is not rendered, and
  one that changes data or runs the component's action does nothing while it is not editable: `Button::click`, a
  `TextField`'s action, value changes (`TextField`, `Checkbox`, `Date`, list choices), the `SearchLov` button, and
  `File` upload. `File` download needs the download button to be drawn, a table row drag needs `setRowDraggableE` true
  for that row, a column drag needs `makeDraggable`, and a sort needs a column the view sorts on.
* **`Label` takes its caption in the constructor** (`new Label('text')`). It has no `setValueE`. A method it does not
  have is forwarded to the application, so calling `setValueE` on a label does not store text. A note whose text
  changes is a `TextField`.
* **`setProp` keeps the value it is given.** `setProp('row', $row)` still holds that object after the view is cleared
  and filled again. `setPropE` stores an expression and evaluates it each time the component renders, so a single
  current row is `setPropE('row', ...)` returning `getFirst()`. Share that row across siblings with a `Group` that has
  `noTag()`.
* **Work that must happen right before a component renders goes in `beforeRenderE`**, not in a `setPropE`. It runs
  on every render and refresh, before the `setPropE` expressions and `setRenderedE`, so also while the component is
  hidden, and it sees the parent's context through `c()`. An embedded screen that passes the parent's selection to its
  own AM does it there, so its props and `setRenderedE` read the updated AM:
  `beforeRenderE('$this->getAM()->setSpecNo($this->c("specNo"));')`. Its return value is not kept, so it puts no
  value in the context the way a `setPropE` used as a hook does.
* **A click finds its row by the link id in the element id**, through the view of the row the component last rendered
  (`getRowByLinkId`). `clear()` does not reset link ids, so an element drawn for a removed row finds no row and the
  handler sees the `DefaultRow`. Draw the container with the `setPropE('row', ...)` again after replacing the row.
* **`refresh()` reuses the context of the last render.** Only a component with its own `setPropE` reads the row
  again. A field refreshed on its own draws the row it was last drawn with. `refreshInRow($row)` needs the row the
  element was drawn for, because the id is built from it.
* **The frontend relies on undefined keys and properties reading as null.** `InitRequest.php` sets
  `error_reporting(E_ERROR | E_PARSE)` and `display_errors=0`, so a warning from a screen and one from the framework both
  stay out of the page. A blank area usually means a fatal error. It is written to the PHP error log and to SLF4J.

### Views and data

* **Bind handling is textual.** `setQuery` finds `:name` outside single quotes, ends the name at a space, `)`, `,`, `|`,
  a tab or a line break, and replaces it with `?` using `String.replaceFirst`. A colon outside single quotes always
  starts a bind, including PostgreSQL's `::` cast; use `cast(x as type)`. Bind names become camelCase.
* **Write binds in `snake_case`.** The name is lowercased before `_x` becomes `X`, so `:client_id` is the bind
  `clientId`, but `:clientId` is the bind `clientid`, and `setBindVar("clientId", ...)` then throws.
* **`setBindVar` throws** when the view has no bind of that name.
* **`setBindVarArray(name, type, value, connection)`** binds an array on Oracle and PostgreSQL. It goes by the type of
  `connection`'s datasource, or of the AM's when `connection` is not a pool connection.
  * Oracle: `type` is a collection type created in the database (`create type NUMBER_TABLE as table of number`), read
    in SQL as `table(:ids)`. It unwraps the pool connection with `getInnermostDelegate`, then builds
    `oracle.sql.ArrayDescriptor` and `oracle.sql.ARRAY` by reflection and binds that array. The framework does not
    compile against the Oracle driver. A connection or driver without those classes reports the failure with
    `am.error` and still calls `setBindVar`, usually with a null array.
  * PostgreSQL: `type` is the element type (`bigint`, `text`; a trailing `[]` is allowed), read in SQL as
    `= any(:ids)` or `cast(:ids as bigint[])` (not `::`, see above). `value` is an object array, a primitive array or a
    collection. The array is created with `createArrayOf` on the connection that runs the query, each time the query
    runs, because a PostgreSQL array belongs to the connection that created it; `connection` only tells the database.
    A null `value` binds a null array. An array made by hand with `createArrayOf` and passed to `setBindVar` belongs to
    another connection than the query's.
  * MySQL: a MySQL database has no array type. The call says so with `am.error` and binds null; write an
    `in (:a, :b, …)` list instead.
* **A query writes columns straight into `row.values`.** It does not call `setValue` or `setValueInternal`. An override
  of `setValue` runs when code calls `setValue`, including a user edit through `setValueFromFrontEnd`, and does not run
  when the row is loaded.
* **`EditViewRow.setValueInternal` returns immediately** when the new value equals the current one, so the column is
  not stored again and not marked modified. `setValue` calls that and then continues, so code after `super.setValue`
  still runs for an equal value. Read the previous value before `super.setValue`.
* **`getView` finds a view as soon as it is created**, also in the AM constructor, but the views are initialized
  (`initInternal`, then `init()`) only by `setDataSource`, which runs after the constructor. Query them after that.
* **The AM's views are fixed when it initializes.** Views created in its constructor are its root views, in the order
  they were created. A view created later is a linked view (`getLinkedView`) or a loose view that only its creator
  knows; `getView` does not find it. Two views with the same name both stay root views, and `getView` returns the
  first (the AM logs a warning); give the second its own name with `nextName`.
* **A row class filled by a query** must be concrete and have a public constructor that takes the `View`. A nested
  class used from another package must be public.
* **`SqlUtil.safeClose` rolls the connection back.** A write on a connection from `getNewConnection` is kept only when
  the code commits before that close.
* **`SqlUtil.nextVal` works only on Oracle and PostgreSQL.** It runs `select nextval('<sequence>')` on a
  `postgresql` datasource and `select <sequence>.nextval from dual` on any other. A MySQL database has no sequences
  (`create sequence` is a syntax error there), so on a `mysql` datasource the query fails ("Unknown table") and
  `nextVal` throws after the database error message. On MySQL, use an `AUTO_INCREMENT` key and read the value the
  insert generated.
* **Column generation probes the query** with `select * from (<query>) col_gen_sub where 1 = 2`, `limit ?` as `limit 1`,
  `offset ?` as `offset 0`, and every other `?` as `null`, including a `?` inside a string literal. A failure prints
  "Error generating columns in View <name>" after the SQL error.
* **Column types are normalised.** `Integer`, `Long`, `Short`, `Double`, `Float` and `BigInteger` columns become
  `BigDecimal`; `java.sql.Date`, `LocalDateTime` and `LocalDate` become `Timestamp`; `Blob` and `byte[]` become
  `SkylinBlob`. A column name with anything but letters, digits and `_` stops column generation; give it an alias.
* **`executeQuery()` and errors.** A `SQLException` is logged and becomes a fatal message box that says only that a
  database error occurred, with a reference to the log entry. Any other exception is printed and swallowed, and the
  view ends up empty.
* **`executeQuery()` with no query** returns before it clears the rows, so rows built in code stay.
* **`setEditableColumns` with a name the view does not have** shows a fatal message instead of throwing.
* **Sorting** compares `BigDecimal` columns as numbers and every other column by its text (`10` before `2`).
* **Linked views run again when a linked value changes.** The comparison is by reference, so a value replaced by an
  equal copy runs the query again too.
* **A linked view without binds runs once.** `getLinkedView(ViewClass.class, 'name')` with no column and bind pairs runs
  `executeQuery()` when it creates the view, and never again by itself, because no linked value can change. The view
  reads its owner row through its `owner` field.
* **`setLov` ignores its mapping arguments.** `setLov(column, LovClass, String... extraMappingOverides)` registers the
  list and never reads the extra arguments. The list's key column must have the form column's name, and choosing a
  row copies only the columns whose names match.
* **`ViewRow.getLov(column)`** returns the row's list of a column registered with `setLov`, created and queried the
  first time it is asked for. `View` has no `getLov`.
* **`setFilterSql(sql, values)`** runs the query at once as `select * from (<query>) filter_sub where 1 = 1 <sql>`,
  with `values` bound to the `?` after the named binds. `<sql>` starts with `and` and names the query's columns
  unqualified (or as `filter_sub.<column>`).
* **On MySQL a `Timestamp` bind moves by the JVM's offset from UTC.** The connection runs in UTC; reading a date column
  keeps the stored wall-clock time, binding a `Timestamp` does not. Bind dates as text, or run the JVM in UTC (see
  [configuration.md](configuration.md#datasourcejson)).
* **Move rows with `ViewRow.transfer`.** It fixes the link id and the cached ids; moving a row by hand does not.
* **Bridge types.** `Long`, `Timestamp` and other objects reach PHP as proxies (`strlen` on one is not its text). A
  `BigDecimal` reaches PHP as a 64-bit float.
* **`AM.error(SQLException)`** shows Oracle application errors 20900, 20901 and 20902 as error, warning and info, and a
  PostgreSQL `RAISE EXCEPTION` (SQLSTATE `P0001`) as error, with the message text the database raised. Any other
  database error is logged with the driver's text under a short reference, and the user sees only "A database error
  occurred (reference …)" (`AM.logDatabaseError`). The same applies to a failed query, a failed connection, a
  `SQLException` during field validation, `setBindVarArray` and `SqlUtil.nextVal`. To show a database message to the
  user, raise it in one of those forms; MySQL has none.
* **The datasource type defaults to `oracle`.** Set `"type"` for MySQL and PostgreSQL. An unknown type stops the JVM
  when the pool first connects.

### Requests, sessions and the JVM

* **Requests of one session run one at a time, in no guaranteed order.** The browser sends a field's change (on blur)
  and a click on the button next to it as two requests. When both arrive together the click can run first and see the
  previous value. Scripted tests should wait for the change request to finish before they click.
* **A JVM restart resets every session.** The next page load builds the screens again under a new session id; a POST
  answers with a reload.
* **The session id from a cookie is used only when the JVM knows the session** (`session.use_strict_mode`). Any other
  id, and any id that is not 22 to 128 letters, digits and `-`, is replaced with a new one.
* **A session ends after `SESSION_TIMEOUT_MINUTES` without use** (default 720, 12 hours), checked every minute by the
  JVM, whatever `session.gc_maxlifetime` says. Requests and WebSocket messages count as use, but not the `CONNECTED`
  and ping replies the framework sends by itself, so a page left open without use does not keep its session: it
  reloads into a new one. `BridgeSession.lastPing` and `hasOpenSocket()` tell that a page is open. At `SESSION_MAX` sessions (default 10000)
  the one unused longest without an open page ends; when every session has a page open, a new visitor gets 503.
* **A new session id at login: `session.renewId()`.** Call it on the AM's `session` once a login succeeds (and at
  logout, if the application keeps the session), and at no other time: it is for security points, not for general
  application behaviour. The id changes when the request ends: the session keeps its screens, the response sets the
  cookie of the new id, and the old id is unknown at once. The session's WebSockets are dropped and the pages reconnect
  a second later with the new cookie, so server pushes in that second are lost. A component request the page sent
  with the old id before the new cookie arrived does nothing (the click is lost, no new session and no cookie), and a
  reconnect with it retries quietly; both for 30 seconds, after which a page that never got the new cookie reloads into
  a new session. Do not use PHP's own calls for it in a request: `session_destroy` and `session_regenerate_id(true)` wait
  forever for the lock the request holds, and `session_regenerate_id(false)` moves the data to an id the JVM does not
  know. A request that cannot set a cookie (`AM.eval`,
  a page load) leaves the new id to the next component request.
* **`restless.php` never creates a session.** A service called without the cookie of a session the JVM holds sees
  `BRIDGE_SESSION` as null.
* **Download links** (`SkylinBlob.getUrl`) are single-use and expire after 10 seconds.
* **`AM.eval(code)` outside a bridge request posts to `http://localhost/skylin/websocket/BackendEval.php`**, which
  needs a web server answering there with a free worker. The body starts with a random token the JVM makes at start.
  `BackendEval.php` answers 403 unless the caller's address is loopback and the JVM confirms the token (bridge command
  `g`), and checks both before it opens the session named in the body. A same-request eval sends the code on the
  bridge and does not wait for a result, so a PHP exception inside it never comes back to Java.
* **A failed `eval` is logged twice.** `InitRequest.php` catches an uncaught exception, including one from a handler
  `eval`, writes it to the PHP error log and to `com.distantmelody.framework.skylin.util.Log.error`, and answers HTTP
  500 when the headers are still open. `Application::backendEval` catches its own failure, logs it the same way, and
  does not throw, so the bridge call that asked for the eval can finish.
* **Framework messages go through SLF4J**, one logger per class. PHP calls
  `java('com.distantmelody.framework.skylin.util.Log')->error($message)` (also `info`, `warn` and `debug`).
  `Out::println` is `FrontEndOut` at info. The jar ships `slf4j-api` and no binding; without a binding those lines are
  discarded. `LOG_PATH` still copies standard output and standard error into the dated files, and each complete line is
  also passed to SLF4J (`skylin.stdout` at info, `skylin.stderr` at error). A line written by an SLF4J appender is not
  passed back.
* **The WebSocket server sets reuse address**, and the startup probe binds port 1001 with `SO_REUSEADDR`, so a restart
  can listen while connections from the previous process are still closing. If the port still cannot be bound, startup
  waits and retries every 20 seconds.
* **The WebSocket server accepts messages up to `WEB_SOCKET_MAX_MESSAGE_SIZE` bytes** (default 1 MB). A larger message
  closes that browser's connection with code 1009; other connections and the server carry on. A screen that sends large
  data through `wsChannelMessage` or `wsChannelBinaryMessage` raises the limit in `FrameworkParams.cnf`.
* **A message that a handler cannot take is dropped, and the connection carries on.** That is a WebSocket or
  `MessageAM` message that is not JSON, nests deeper than `J.MAX_DEPTH` (500), or has a number past melody-json's
  limits. A handler that throws or overflows the stack loses only its own message on the WebSocket. On the bridge, a
  command that fails closes its connection, so the PHP request fails at once instead of waiting for a reply.
* **`AM.eval` that cannot wait for an answer runs on a new thread** (an eval from a bridge thread without a
  same-request eval, or with `forceNewRequest`). Its call to `BackendEval.php` waits at most 120 seconds for the answer
  (melody-http's default read timeout).
* **`ServiceUtil` calls have limits** (melody-http 1.1.0): 10 seconds to connect, 120 seconds between bytes of the
  response, 64 MB per response, and no redirects unless the call passes `SUFollowRedirects`. `SUTimeout` and
  `SUMaxResponseSize` change them. A call answers with the body the service sent, whatever the status, and
  `SUResponseCode` has the status. A call that fails (no connection, a timeout, a response over its limit) answers
  empty; without an `SUError` it is logged through `java.util.logging`.
* **A WebSocket connection without a known session is closed** after the server sends `FORCE_REFRESH`. The session comes
  from the `PHPSESSID` cookie of the WebSocket request, so the cookie must reach port 1001 through the proxy.
* **The session cookie is HttpOnly**, so page scripts cannot read `PHPSESSID`. It is SameSite=Lax unless php.ini sets
  `session.cookie_samesite`.
* **Classes under `APPLICATION_PACKAGES` must be in `bin/`.** A class that is missing there does not load, even when it
  is on the classpath. Entries of `APPLICATION_PACKAGES` are not trimmed.
* **Each AM class has a class loader of its own** for the classes under `APPLICATION_PACKAGES`. Static fields of a
  helper class are not shared between two AM classes, and an object made under one is not an instance of the class
  the other sees. Static state that every AM shares goes in a class outside `APPLICATION_PACKAGES` (see
  [architecture.md](architecture.md#class-loading-and-hot-reload)).
* **`SecurityContext.login(user, domain)` and `login(user, options)` without `LoginPassword` do not check a password.**
  They collect roles only.
* **`SecurityContext.getUsername()` answers `TEST`** while nobody is logged in.
* **`SHUTDOWN_DAILY`** makes the JVM exit at midnight; something has to start it again.

## Not tested

* macOS. The JDK supports Unix domain sockets there and the socket path is `/tmp/skylin/bridge.sock`, but it has not been
  run there.
* The TCP fallback for Windows before 10 1803.
* Parts of the PHP frontend have not been reviewed for PHP 8 changes: old `each()` / `create_function` style code, and
  string to number comparisons. The paths that screens use (rendering,
  tables, lists, tabs, templates, login) work on PHP 8.3.
* The two socket path functions (`BridgeListener.bridgeSocketPath` in Java and `skylinBridgeSocketPath` in PHP) are kept
  in sync by hand; `php/tests/socket-path.php` compares them.

## Changes compared with the original Skylin

### PHP frontend

* PHP 8 port: `InitRequest.php` lowers the error level; `bridge/java.php` declares `class java` before
  `session_start()` (PHP 8 does not hoist the class, and the stored session holds `java` proxies);
  `Table::handlePageLimit` uses explicit casts (`$rowCount.''-1` was a `TypeError` in PHP 8, which broke every
  `Table`); undefined variables in `Date.php` and `ChoiceLov.php` are initialised.
* `TextField` escapes its value by default; `noEscape()` turns that off. A screen written for the original Skylin that
  puts HTML into a `TextField` value now shows the tags as text until it calls `noEscape()`.
* Since 1.1.3 `Label` and `Button` text escape by default too, each with `noEscape()`; a label or button text that holds
  HTML or an entity such as `&nbsp;` shows it as text until it calls `noEscape()`. Table headers made from a column
  name or `setColHeaderTextE` are labels, so they are escaped. Attribute values are always escaped: the `src` of
  `Image`, `IFrame` and a button image, `IFrame` `onload`, `TextField` `placeholder`, `Progress` `value` and `max`,
  and the `EXTRA_JS` script sources. The stray `"` that `TextField` wrote before `placeholder` is gone.
* Since 1.1.3 an editable `ChoiceLov` sits in the same tip as a `TextField` (`<id>_tip`, a `TextField_tip_disabled`
  div around the `<select>`), so it shows validation errors: under `validate()` and straight after a refused choice.
  A stylesheet rule that expects the `<select>` as a direct child of its container needs the tip in between.
  `refresh()` of an editable `TextField` or `ChoiceLov` replaces the tip with the new markup instead of nesting a
  second tip inside it.
* Since 1.1.4 a POST to a component endpoint or `restless.php` that another origin's page sent is refused with 403
  (`RequestOrigin`; the browser's `Sec-Fetch-Site` must be `same-origin`, else the host of `Origin` must be the request's
  `Host`). A page of a sibling subdomain, or one that embeds Skylin components from another host, can no longer post to
  them. The proxies in front of PHP must pass those headers through.
* Since 1.1.4 `Group::setText` headings, the `Date` value and `Template` string bindings (`setString`, `setStringE`)
  are escaped, each with `noEscape()`, and so is the page title. A template string that holds HTML, or that a script
  reads as JSON or code, shows escaped until the template calls `noEscape('name')` (or `noEscape()` for all of its
  strings); one the screen escaped itself (`htmlspecialchars`) is escaped twice until that call is removed.
* Since 1.1.4 the setters without `E` take a value, never code (see "Setters without `E` take a value" above).
  `setText('Cost: $5')` shows the `$`, where it used to be read as a PHP variable. A flag setter given code, such as
  `setRendered('$this->c("x")')`, throws; use `setRenderedE`. `SearchLov::setInListValidation` works. New:
  `IFrame::setUrl` and `setUrlE`; the column name of a dynamic table column's header checkbox is a property.
* Since 1.1.4 the bundled jQuery is 3.7.1 (`skylin/jquery-3.7.1.min.js`, was 3.2.1). Since 3.5, HTML given to
  `.html()`, `.append()` and the like is no longer rewritten: a self-closing tag that is not a void element
  (`<div/>`) is no longer expanded to `<div></div>`, so a page script must write the closing tag.
* Since 1.1.4 every component handler checks what `Button::click` checked: a posted action for a component that is not
  rendered, or not editable where that matters, does nothing (see "Permission checks run on the server" above). New:
  `TabStrip::closeTab` (the close button) and `Table::getRowDraggable`. A screen that relied on a hidden or read-only
  component still taking an action, a `TextField` link, a `SearchLov` button, a tab change, has to make it rendered
  and editable.
* Since 1.1.4 the JVM ends sessions itself: after `SESSION_TIMEOUT_MINUTES` without a request or a WebSocket message
  (default 720; it was 180 minutes, and only when a PHP request happened to run gc), with at most `SESSION_MAX`
  sessions (default 10000; see [configuration.md](configuration.md#runtime)). WebSocket messages count as use, so a
  page left open no longer loses its session. Sessions that only had a JVM side, and session files without a session,
  are cleaned up too. `restless.php` no longer creates a session, for a missing cookie or for a made-up id (bridge
  command `h`, new, binds only a session the JVM holds); a new session beyond `SESSION_MAX` gets 503 from `java.php`
  (command `8` replies `f`).
* Since 1.1.5 `TipGroup`, new: a `Group` whose `setTooltip($com)` component shows in the black tooltip box at the
  pointer while the pointer is over the group (see "Details on hover (TipGroup)" in
  [building-a-screen.md](building-a-screen.md#details-on-hover-tipgroup)). `deferTooltip()` renders it on the server
  only when the pointer rests on the group (`alwaysReload()`, `setOnDeferredRenderE`). `Group` has two protected hooks
  for subclasses, `groupClasses()` and `renderAfterChildren($context)`; a subclass that already had a method of either
  name now overrides it.
* Since 1.1.5 a `setdiv` response for an element that is not on the page is skipped, where it used to stop the rest of
  the response with a script error.
* Since 1.1.5 `index.php` loads `skylin.css`, `skylin-precontent.js` and `skylin-postcontent.js` with the Skylin
  version as `?v=` (`SKYLIN_VERSION` in `skylin/Version.php`, defined on every request), so browsers fetch them again
  after an upgrade. A release bumps `SKYLIN_VERSION` with the poms; `php/tests/version.php` fails when they differ.
* Since 1.1.5 every page has `<meta name="generator" content="Skylin 1.1.5">` (the `SKYLIN_VERSION`) in its head.
* Since 1.1.6 a frozen `Table` (`setFrozen`) keeps the classes added with `addClass`, after its `table_frozen` class;
  it used to render `table_frozen` only. A page script that compared `className` with `'table_frozen'` has to test
  `classList.contains('table_frozen')`.
* Since 1.1.6 `Table::fillHeight($minHeight = 150)`, new, gives the rows the height left on the page, measured by
  `skylin-precontent.js` (see "A table that scrolls inside itself" in
  [building-a-screen.md](building-a-screen.md#a-table-that-scrolls-inside-itself)). `setHeight` takes any CSS height
  as well as pixels (a number still means pixels), and `setHeight(null)` takes the height away. The rows of a table
  that is not frozen now scroll past that height; they used to be cut off there.
* Since 1.1.6 a frozen table with a height (`setHeight`, `fillHeight`) works: both halves scroll with one vertical
  scrollbar, `table_frozen_vscroll`, right of the half that scrolls sideways, and with the mouse wheel over either
  half. The vertical scrollbar of a table with a height used to be on the left (`direction: rtl` with a 16 pixel
  spacer heading); there is no spacer heading any more. A frozen table's body is now in `table_frozen_body`, its left
  half in `table_frozen_left`, and both tables with a height have `data-scroll` (`data-fill` with `fillHeight`).
* Since 1.1.6 a refresh keeps the scroll position of every frozen table, and of every table with a height, in what it
  replaces, down and sideways. Before, only the sideways position of a frozen table that was itself replaced was kept.
* Since 1.1.7 the page script skips the resize of a table that a refresh has already replaced. While the browser tab
  was in the background, refreshes (a screen that polls) replaced frozen tables whose resize was still waiting for a
  frame, and each of those resizes failed with "Cannot read properties of null (reading 'insertBefore')"; a table with
  a height lost its scroll position the same way. The paging buttons of a table no longer fail in 1.1.6's
  `resizeTable` after a page change.
* Since 1.1.7 `resizeTable` leaves a table as it is when nothing it is sized by has changed since it last sized it:
  the width of its parent and of the window, the height of the window, the full height of its rows, and with
  `fillHeight` the height of the page area and where the rows start in it (`tableFit`). Showing a tab or opening a
  splitter resizes the tables in it, and sizing a large frozen table again took two extra layouts of all its rows (it
  hides the table to measure its parent) for the same sizes. A table that is replaced, or not displayed, is sized as
  before.
* Since 1.2.0 the `Date` calendar is Vanilla Calendar Pro 3.4.2 (MIT, `skylin/dependencies/vanilla-calendar-pro`),
  in place of Pikaday and moment.js (`skylin/dependencies/pickaday` is gone). It opens from the calendar button only,
  in a popup on the page body above a `ModalPanel`, starts on the field's date, and sends the field's change once when
  it closes. Escape closes it and puts the value back. `index.php` loads its script and stylesheet with the same `?v=`
  as the Skylin files, the stylesheet before `skylin.css`. A page script or stylesheet that used `Pikaday`, `moment` or
  the `.pika-*` classes has to drop them.
* Since 1.2.0 `Date::includeTime($precision = 0)`, new, shows and takes a time after the date in the same `Timestamp`
  column: `dd-MMM-yyyy HH:mm` (0) or `dd-MMM-yyyy HH:mm:ss` (1), and the calendar picks the time as well. Skylin adds
  the seconds box and slider with 1, and an up and a down arrow on each time box that step it by one (round from the
  end to the start, without carrying into the next unit). Precision 2 (milliseconds) is reserved and throws. A value
  it cannot parse is refused with "Invalid Date and Time Format". On the Java side it is
  `Util.stringToDateTime(s, precision)`.
* Since 1.2.0 the message dialog (`Response::info`, `warn`, `error`, `fatal`, and the errors the backend reports) shows a
  message once while it is open: one with the same type and text as a message it already lists is left out, so an error
  repeated for every row of a table is one line.
* Since 1.2.1 Enter in a `Date` field sends its value and then runs its `setActionE`, as Enter in a `TextField` does;
  the field had no Enter handler, so its action never ran. Text that is not a date is refused as before and the
  action does not run. Enter while the field's calendar is open closes it and sends the field's text. `Date.php`
  takes the request as `changeDate` with `dateEnter`, because `TextField.php`'s `linkClick` would run the action
  before the date was read.
* Since 1.2.1 the WebSocket's `CONNECTED` and the replies to the server's ping no longer count as use of the session
  (`BridgeSession.lastActivity`); they set `BridgeSession.lastPing`, new. A page left open without use loses its
  session after `SESSION_TIMEOUT_MINUTES` and reloads into a new one, where 1.1.4 to 1.2.0 kept it as long as the tab
  was open. Requests, template messages and binary messages still count. A screen that only receives server push (an
  AM's `update`, `AM.eval` outside a request) needs a request or a template message to keep its session. Code that
  read `lastActivity` to tell whether a page is open has to use `hasOpenSocket()` or `lastPing`.
* Since 1.2.1 `BridgeSession.renewId()`, new, gives the session a new id at the end of the request, keeping its
  objects and dropping its WebSockets (see "A new session id at login" above). For it, the session handler's close
  (`b,4`) answers `renew` when a new id was asked for, bridge command `i`, new, moves the session and its file to the
  new id, `Response::send` sets the new cookie before it sends the response, and `BackendEval.php` defines
  `SKYLIN_BACKEND_EVAL`. A WebSocket connection now holds its session and its handshake's id, and is closed without a
  reload at a message once the session has another id.
* Since 1.2.2 the JVM knows an id given up by `BridgeSession.renewId()` as renewed for 30 seconds
  (`SessionExpiry.isRenewedId`, `RENEWED_ID_MILLIS`), so the requests the browser sent with it before the new cookie
  arrived no longer undo the renewal. `java.php` asks before `session_start()` (`BridgeSessionHandler::isRenewedCookie`,
  session command `b,8`, new): a component request (POST) with a renewed id gets an empty response (`0-`) and runs
  nothing, where 1.2.1 started a new, empty session whose cookie could replace the new id's. A WebSocket handshake with
  a renewed id is closed without a word, where 1.2.1 told the page to reload, so the page retries every second until
  the cookie arrives; once the id is forgotten, a page that never got the cookie is told to reload as before. A page
  load with a renewed id still starts a new session.
* Since 1.2.3 copying a selection that reaches over more than one cell of a shown `Table` copies the rows it touches,
  as tab-separated text and as an HTML table (a `copy` listener in `skylin-postcontent.js`), so they paste as rows and
  columns in a spreadsheet, a mail or a chat. The browser used to copy every cell on a line of its own, because a
  table is drawn with div elements. See "Copying rows" in
  [building-a-screen.md](building-a-screen.md#copying-rows).
* Since 1.2.3 `setFilterSql` names its derived table `filter_sub` (without `as`, which Oracle refuses before a table
  alias), so a filtered view runs on MySQL and on PostgreSQL before 16, which refused the derived table without an
  alias.
* Since 1.2.3 `setBindVarArray` binds a PostgreSQL array too (the element type, created with `createArrayOf` on the
  connection that runs the query), and on MySQL says that the database has no array type. It used to try to build an
  Oracle array on every database. Oracle is unchanged.
* The `E` setters accept closures (`Expression::toExpression`).
* `Application::render()` gives the wrapper div of an application that has another one pushed on top of it the
  application's own classes. `Grid` puts the classes added with `addClass` on its root div.
* The browser response counts its lengths in UTF-16 code units, so text outside ASCII is cut in the right places.
* Brought over from the pitsrc copy of Skylin: `FileArea` (drop files on an area; it posts to `restless.php`, where the
  pitsrc version used `rest.php` with the session id in the header), `$this->id` finding a component, `finalInit()` for
  every AM after the screen file, `Component::setRendered`, `TabStrip::setTabRenderedE`, and `Splitter::setClosed`,
  `Splitter::setClosedE` and `Table::setHeight` returning the component for chaining. The `FileArea` port escapes the
  file names it writes, accepts a closure in `setViewE` and `afterUploadE`, ignores an upload notification for a
  component that is not a rendered `FileArea`, handles `dragover` so the browser fires `drop`, reads folders of any
  size, and uploads one file at a time with the file name URL-encoded. It sends the view's upload token instead of the
  column names (`View.allowFileUpload`), so `FileUpload` writes only to views and columns a `FileArea` opened. The
  token is replaced on every render of the area and withdrawn when the area renders not editable (`setEditableE`, new)
  or not rendered.

### Java backend

* Framework messages go through SLF4J. `LOG_PATH` still copies standard output and standard error into the dated files, and each of those lines is also passed to SLF4J. An uncaught PHP exception is written to the PHP error log and to `com.distantmelody.framework.skylin.util.Log`.
* MySQL support in `DatabaseConnector` (see [configuration.md](configuration.md#datasourcejson)).
* The AM finds views by name in a map filled as each view is created. The original sorted its views by name when it
  initialized and looked them up with a binary search (plus a one-entry cache), so `getView` failed in the
  constructor, and `views` is now in creation order instead of name order.
* Oracle `ROWID` handling was removed from `EditView` and `EditViewRowDeleted`. `View.setBindVarArray` builds an
  `oracle.sql.ARRAY` by reflection, so the framework does not compile against the Oracle driver. Calling it without
  that driver fails. Oracle remains a datasource type.
* `Short`, `Float` and `BigInteger` columns become `BigDecimal` too (the original widened `Integer`, `Double` and
  `Long`), and `LocalDateTime` / `LocalDate` columns are mapped to `Timestamp`, which is what the MySQL driver returns for
  `DATETIME` / `DATE`.
* Column generation probes `limit ?` / `offset ?` as `limit 1` / `offset 0` (it used `limit null`), so a list view can
  use `limit :max_rows`.
* The bridge uses a Unix socket on Windows 10 and later too, with junixsocket 2.11.1 (`junixsocket-common` plus
  `junixsocket-native-common`, which carries the Windows library). It parses bytes and decodes UTF-8 once per value.
* `Server` starts Apache itself only when `APACHE_EXEC` is set (the original always did on Windows).
* Datasources can be registered from code (`Server.addDataSource`, `CONFIG_CLASS`), and `DATASOURCE_FILE:disabled`
  skips the file.
* `BackendEval.php` runs code only for a loopback caller with the JVM's token. `AM.websocketRefreshComponent` and
  `skylin/websocket/RefreshComponent.php` are gone: refresh with `eval("$this->com('id')->refresh();")`.
* `rest.php` and `restless.php` create only `HttpServlet` subclasses. The original created any class named in the URL
  and cast it afterwards, so the constructor of a class that is not a service ran.
* `MessageAM` ignores `sessionId` in the body and uses only the session of the request (the `PHPSESSID` cookie through
  `restless.php`).
* `FileUpload` takes the session from the request too, so it is called through `restless.php`, not `rest.php`. Its
  `Authorization` header is `<view id>_<token>_<file name>` instead of
  `<view id>_<name column>_<blob column>_<session id>_<file name>`: no session id, the columns come from the grant the
  token names (`View.allowFileUpload`), and the file name is URL-encoded. A view takes uploads only after a `FileArea`
  has rendered for it.
* Session ids are checked. The original used the `PHPSESSID` cookie as it came, in the session file name
  (`sess1_<id>`) and in bridge commands, so an id such as `../../file` reached files outside the save path, and an id
  with a comma changed the command. PHP and the JVM now accept only 22 to 128 letters, digits and `-` (open sends an
  empty id instead, and the other session commands and the session bind refuse it), and the JVM refuses a session file
  outside the save path. `BridgeSessionHandler` turns on `session.use_strict_mode`, implements `validateId` (bridge
  command `b,7`, new), `create_sid` (32 hex digits) and `updateTimestamp`, and uses the PHP 8 method signatures. An id
  the JVM does not know is replaced, so a JVM restart gives every browser a new session id (the original kept the id
  with an empty session). `restless.php` attaches no session for a cookie that is not a valid id, and `java.php` stops
  the request with a 500 when the JVM refuses the session id.
* The WebSocket takes the session from its handshake cookie. The original read `PHPSESSID` in JavaScript and sent it
  in every message, and the server used the id in the message, so the cookie could not be HttpOnly. Messages no longer
  carry a session id. The session cookie is now HttpOnly and, by default, SameSite=Lax.
* Custom messages are addressed to a template instead of an AM and a channel name. The original addressed them as
  `<AM id>` plus a free channel name (`DEFAULT` unless given); a template now gets its channel from the
  `<skylin_channel>` binding, which also names its application and the row it rendered on. A template on a row talks
  to the row, which passes messages to its own AM unless its class handles them. Replaced, with no compatibility
  layer:
  * Java: `receiveMessage(J)`, `receiveMessage(J, channel)`, `receiveBinaryMessage(bytes, channel)`, `customMessage`
    and `customBinaryMessage` became `AM.receiveChannelMessage(J, templateId, row)` and
    `receiveChannelBinaryMessage`, `ViewRow.receiveChannelMessage(J, templateId)` and
    `receiveChannelBinaryMessage`, and for sending `AM.channelMessage(message, templateId)`,
    `AM.channelMessage(message, templateId, row)`, `ViewRow.channelMessage(message, templateId)` and the matching
    `channelBinaryMessage`s. The application id is part of the channel but is not passed to these methods: an AM
    sends with its own.
  * JavaScript: `registerToMessageChannel(amId, func, channel)`, `deregisterFromMessageChannel`,
    `deregisterAllFromMessageChannel`, `wsAmMessage(amId, message, channel)`, `wsAmBinaryMessage` and
    `messageAM(amId, message, channel)` became `registerChannel(channel, func)`, `deregisterChannel(channel)`,
    `wsChannelMessage(channel, message)`, `wsChannelBinaryMessage(channel, bytes)` and
    `messageChannel(channel, message)`. A channel has one handler: registering again replaces it (the original added
    another handler each time a template's script ran again).
  * Messages: `AM,<channel>,<message>` instead of `AM,<app id>,<AM id>,<channel name>,<message>`,
    `custom,<channel>,<message>` instead of `custom,<AM id>,<channel name>,<message>`, binary headers to match, and
    the `MessageAM` body `{"channel":...,"message":...}` instead of `{"amId":...,"channel":...,"message":...}`.
  * A message without a handler is dropped silently. The original logged it, with its content, to the browser
    console, and logged every binary message's header.
* Since 1.2.3 `Server.customParams` (and the servlet context's `params`, the same map) is a `HashMap<String,Object>`,
  so a `CONFIG_CLASS` can put a `J` in a custom param and applications read it with `Util.getCustomParamJ`, new.
  `Util.getCustomParam` still returns a `String`; both cast. `getInitParameter` returns only string values (`null` for
  others), because `Application.php` loads every init parameter into `ContextParams` when a session starts.
  `CustomParams.cnf` still gives only strings.
* Since 1.2.4 `Server.customParams` (and the servlet context's `params`) is a `ConcurrentHashMap<String,Object>`, so
  an application can put a value from any thread, such as a `STARTUP_THREAD` that reloads one, while requests read the
  map. With a `HashMap`, a put that added a key could resize the map under a reader, which then missed keys that were
  there. `ConcurrentHashMap` is not a `HashMap`, so an application compiled against an earlier version must be
  compiled again (otherwise `NoSuchFieldError`). The map takes no `null` key or value: `put` with a `null` throws
  `NullPointerException`. `Util.getCustomParam`, `Util.getCustomParamJ` and `getInitParameter` still return `null` for
  a `null` name.
* Since 1.3.0 a component has `beforeRenderE($e)`, which runs at the start of every render and refresh, before the
  `setPropE` expressions and `setRenderedE`, and returns the component. Before, a screen put such work in a `setPropE`
  whose value nothing read, such as `setPropE('dummy', 'prepare(); return false;')`. `afterRenderE` now returns the
  component too, so both chain like the other setters.
* Since 1.4.0 Skylin needs Java 25 (was 21): the jar is built with `--release 25`, so an application compiles with
  `release 25` or lower and runs on a Java 25 JVM. `AM` no longer has its empty `finalize()`. The thread that
  `AM.eval` starts for a new request from a bridge connection is a virtual thread; bridge connections keep platform
  threads (see "Accepting" in the architecture notes).
* Since 1.4.0 Skylin uses melody-json 1.1.0 and melody-http 1.0.3.
  * melody-json parses in one pass, with the limits above. Text that nests too deeply used to overflow the stack, and
    a `StackOverflowError` on a WebSocket worker stops the whole WebSocket server. Text after the value, or a missing
    closing bracket, now fails; before, it was cut off or read wrongly.
  * melody-http calls used to wait forever, read any size and follow redirects; see the `ServiceUtil` note above. A
    call that needs longer passes `SUTimeout` (`SUTimeout(0)` waits without a limit).
* Since 1.4.2 Skylin uses melody-http 1.0.4. A status of 400 or more answers with the body the service sent and is no
  longer a failure: nothing goes to `SUError` or the log. Before, it answered empty, with an exception in `SUError`. A
  call that took an empty answer or an `SUError` for a refused request checks the status in `SUResponseCode`.
* Since 1.4.3 the JVM refuses a WebSocket handshake that another origin's page sent, as it refuses such a component
  POST since 1.1.4 and by the same rule (see "WebSocket" in the architecture notes): the browser's `Sec-Fetch-Site`
  must be `same-origin`, else the host of `Origin` must be `Host` or an entry of `X-Forwarded-Host`. A page of a
  sibling subdomain can no longer open the WebSocket with the user's cookie, and a client that sends neither header
  (a script, a test) is refused. The proxies in front of the JVM must pass those headers through; Apache's
  `ProxyPass` does.
* Since 1.4.3 a POST with neither `Sec-Fetch-Site` nor `Origin` is refused with 403 too (`RequestOrigin`); before, it
  passed. Every current browser sends at least `Origin`, and the JVM's call to `BackendEval.php` sends
  `Sec-Fetch-Site: same-origin`. A caller outside the browser that posts to `restless.php` (for example to `MessageAM`)
  or a component endpoint must send `Sec-Fetch-Site: same-origin` or an `Origin` of the request's host.
* Since 1.4.3 the external commands are gone: `skylin/ExternalCommand.php`, `skylin/ExternalCommandRoles.php`,
  `skylin/ExternalCommandSessionless.php`, `Application::setExternalCommandHandler()`,
  `Application::handleExternalCommand()`, `Application::passExternalCommand()`,
  `Component::handleExternalCommand()` and `Component::genToken()`. They had not worked since the WebSocket changes;
  the three pages and `genToken()` needed APC. The `HOST` and `PORT` framework settings, read only by `genToken()`,
  are no longer read. What only they used is gone with them: the proxy's `setExtra()` and `getExtra()`, by which a
  component's security context led back to the component, and `SecurityContext.getId()` with the random id each
  security context made. `Component::forceNewSecurityContext()`, which nothing called, is gone too.
* Since 1.4.3 `WEB_SOCKET_ALT_PORT` is gone: the browser always opens the WebSocket on the page's own host and port,
  through the web server's proxy. A setup that set it and let the browser reach port 1001 directly must proxy
  `SessionSocket` instead (see the proxy setup in the running notes). A page on a port other than 80 or 443 now
  connects too; before, the script put port 80 or 443 after the page's host and port.
* Since 1.4.3 `Group::add()` and `Group::replace()` take the component by value. They took it by reference, which PHP
  8.6 refuses for an expression such as `$group->add(new Label('x'))` (an `Error`; earlier versions gave a notice).
  An object is passed as a handle either way, so a caller sees no difference.
* Since 1.4.3 a Java proxy (`java` in `skylin/bridge/java.php`) is stored in the session through `__serialize()` and
  `__unserialize()` instead of `__wakeup()`, which PHP 8.5 discourages. It still records the ids of the proxies read
  back, which the JVM keeps while it releases the session's other objects. The stored form differs from earlier
  versions', which is no concern across an upgrade: a session does not outlive its JVM.
* Since 1.4.3 a `Checkbox` takes its checked and unchecked values from the type of its column: `true` and `false` for
  a `Boolean` column, `1` and `0` for a number column, and `Y` and `N` for any other (`ViewRow.getCheckboxValues`).
  `Checkbox::setOnOff($on, $off)` sets them for one check box. Before, it always wrote `Y` and `N`, so on a number
  column it never showed checked and a click was refused as "Invalid number", and on a `Boolean` column a click
  wrote the text `N`. A check box on a text column works as before. `View.setCheckBox()`, which stored values that
  nothing read, is gone; remove its calls. `TextField`'s value change turns only an empty string into null, where it
  also turned `false` into null.
* Since 1.4.3 the page script no longer sets the `DEVICE_ID` cookie, a random id per browser that lasted until 2037
  and that Skylin itself never read. An application that wants a lasting id for a visitor without an account sets
  its own cookie, preferably from the server, HttpOnly and from a secure random source. The script's global
  `getCookie()` and `uuidv4()`, which only that cookie used, are gone too; `setCookie()` stays.
* Since 1.4.3 a filter field in the `SearchLov` popup takes no letters when its column is a number column
  (`View.getHtmlInputType`, which `ViewRow.getHtmlInputType` now asks too): it stops the same keys as a `TextField` on
  one. Pasted text loses everything but digits, `.` and `-`, because no server checks a filter. Before, letters could
  be typed and hid every row.
* Since 1.4.3 a pool opens a new connection for every one it closed because the database had dropped it (a restart, a
  failover, a computer that slept). It closes the dead one first and stays at its size. Before, a dead connection that
  a request found was closed but still counted, so nothing took its place: after each such drop the pool could be
  smaller, until requests waited for a connection ("is out of available connections" in the log) and only a restart of
  the JVM helped. A connection that code took and never closed still counts, is not replaced and is not taken back;
  `SkylinDataSource.getAllConnectionsSnapShot()` has the time and the stack trace of each one in use.
* Since 1.4.3 a pool has its type and its smallest and largest size before it opens its first connection. Before, its
  thread was started first and could read the defaults: a MySQL or PostgreSQL pool then asked for an Oracle address
  ("No suitable driver found for jdbc:oracle:thin:..." in the log) and had no connections until it tried again a
  minute later. It could happen to any such pool at any start. `Server.addDataSource` and `datasource.json` are
  unchanged. Code that makes a `SkylinDataSource` itself passes the sizes and the type to the constructor;
  `setType()` is gone.
* Since 1.4.3 Skylin uses melody-http 1.1.0, which calls through the JDK's `HttpClient` instead of `HttpURLConnection`.
  The methods and options of `ServiceUtil` are the same. What an application can notice (its README has the full list):
  * A POST is sent once. Before, it was sent a second time without telling when the connection dropped before the
    answer, although the service could have handled the first one. Such a call now fails, and the caller decides.
  * A response that ends before its declared length fails; before, the part that had arrived was the answer.
  * Headers that start with `Sec-`, and `Origin`, are sent; before, they were left out without telling. The call to
    `BackendEval.php` needs this, as its `Sec-Fetch-Site` is what `RequestOrigin` lets it through on.
  * A host name with an underscore fails, and `HttpsURLConnection.setDefaultSSLSocketFactory`, `CookieHandler` and
    `Authenticator` no longer have an effect on these calls.
  * New: `SUTrustCertificate` trusts a company's own CA or a self-signed certificate, only for the calls that pass it.
* Since 1.4.0 Skylin uses Java-WebSocket 1.6.0 (was 1.5.7) and jakarta.servlet-api 6.1.0 (was javax.servlet-api
  3.0.1). This breaks every service: it imports `jakarta.servlet` instead of `javax.servlet`, and the methods Servlet
  6.0 removed (`HttpServletResponse.encodeUrl`, `setStatus(int, String)` and the like) are gone. The request and
  response stay in memory, so their streams are always ready, and `setReadListener`, `setWriteListener`, `upgrade`
  and `changeSessionId` throw: Skylin services have no asynchronous I/O, protocol upgrade or HTTP session.
* Since 1.4.0 the bridge uses the JDK's own Unix domain sockets instead of junixsocket, so the JVM loads no native
  library and runs the same on every OS and processor (Intel or ARM). `-Dorg.newsclub.net.unix.library.tmpdir` is no
  longer read and can go from start scripts. The socket path, the TCP fallback and the protocol are unchanged, so
  the PHP side is too. Measured on Windows over the Unix socket, a small round trip, a 256 KB round trip and a whole
  request (connect, bind the session, one call, close) each take less time than with junixsocket
  (`BridgeBenchmark`, run with `-Dskylin.benchmark=true`). The idle timeout is kept by one watchdog thread. When
  accepting fails (for example at the open file limit), the listener now retries every 100 ms; before, it retried
  at once in a loop that kept a processor busy. When the OS refuses a thread for a connection, the listener closes
  that connection and carries on; before, the error ended the listener and the bridge took no connections until the
  JVM was restarted.
* Since 1.4.0 the bridge socket is in each OS's place for the sockets of services: `/run/skylin/bridge.sock` on Linux
  (was `/sky/bridge.sock`), `C:\ProgramData\skylin\bridge.sock` on Windows (was `C:\sky\bridge.sock`) and
  `/tmp/skylin/bridge.sock` on macOS (was `/tmp/sky/bridge.sock`). The JVM and PHP change together, but a
  deployment that creates the directory (and sets its owner and permissions) must create the new one. On Linux
  `/run` is emptied at boot, so outside a container use `RuntimeDirectory=skylin` in the JVM's systemd unit.
* Since 1.4.0 a WebSocket message handler that overflows the stack loses only that message; before, it stopped the
  WebSocket server for every user. A bridge command that throws, or overflows the stack, closes its connection; before,
  no reply was sent and the PHP request waited until its own timeout (with a `StackOverflowError`, the bridge thread
  ended and left the socket open).
