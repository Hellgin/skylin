# Skylin: guide for agents

Skylin is a server-side UI framework. A screen is a PHP file that builds a tree of components (`Group`, `TextField`,
`Table`, ...). The tree lives in the PHP session and renders HTML on the server. Data and business logic live in a Java
process, the Skylin JVM, as application modules (`AM`), views (`View`) and rows (`ViewRow`). PHP calls the JVM over a
local Unix socket for every value it shows. A click is a POST that runs a handler on the server and returns a list of
DOM updates.

## Read in this order

1. [docs/architecture.md](docs/architecture.md): the parts, a request end to end, the bridge, sessions, class loading.
2. [docs/building-a-screen.md](docs/building-a-screen.md): a tutorial from a static screen to search, edit, drill-down
   and templates, with code.
3. [docs/configuration.md](docs/configuration.md): every key of `FrameworkParams.cnf`, `CustomParams.cnf`,
   `datasource.json`, security providers, `php.ini`.
4. [docs/running.md](docs/running.md): requirements, layout, starting the JVM, the web server, hot reload,
   troubleshooting.
5. [docs/framework-notes.md](docs/framework-notes.md): behaviour that is easy to get wrong, known limits, changes
   compared with the original Skylin.

## Rules that matter most

* **Handlers are static code strings.** `setActionE`, `setRenderedE`, `setValueE` and every other `...E` setter take a
  string or a closure; a closure is converted to the text of its body and may use only `$this`, superglobals and
  variables it assigns itself (no parameters, no `use`, no `fn`, one closure per line). Never build a handler string
  from request input or database values. Read data when the handler runs: `$this->r()` (row), `$this->c('name')`
  (context), `$this->a()` (application), `$this->s()` (security), `$this->com('id')` or `$this->id` (component; a
  component id hides a view of the same name, which stays reachable as `$this->getAM()->ViewName`).
* **Setters without `E` take a value, never code.** `Button::setText` and `setTitle` keep the text as it is;
  `setRendered`, `TextField::setEditable` and the other flag setters take `true` or `false` (or `'true'`, `'false'`,
  `1`, `0`) and throw on anything else. A value worked out when the component renders goes to the `E` variant.
* **Bind fields to columns.** `new TextField('col')` reads and writes `col` of the context row, takes its editability
  from `ViewRow.isUpdateable` and its input type from the column type. Set the row with `setProp('row', $row)` on a
  container, or use `Iter` / `Table`, which set it per row. A row that is replaced is `setPropE('row', ...)`: it is
  read at every render of that container, and a click finds its row by the link id in the element id (see
  [docs/architecture.md](docs/architecture.md#how-a-component-finds-its-row)).
* **`Iter` is for lists.** One row is a `Group` with `setPropE('row', ...)`. A form view creates its row once in
  `init()`; load values into that row instead of `clear()` and `newRow()`.
* **Fill a `Template` with components.** Data fields, inputs, buttons and every part that shows or hides (a `Group`
  with `setRenderedE`) go into binding points as Skylin components. The HTML keeps only fixed layout, text, style and
  script. A template for one screen writes its fixed values into the HTML instead of binding them.
* **Escape through the components.** `TextField` and `Date` values, `Label` and `Button` text, `Group::setText`
  headings and `Template` string bindings escape by default; `noEscape()` turns that off for HTML written by the
  developer. `ChoiceLov` and `SearchLov` escape, and attribute values (`src`, `onload`, `placeholder`, `value`) are
  always escaped.
* **SQL uses named binds** (`:snake_case` in the query, `setBindVar("camelCase", ...)`). Never concatenate input into
  SQL. A colon outside single quotes always starts a bind.
* **Columns are camelCase** (`customer_id` is `customerId`). Number columns are `BigDecimal`, dates are `Timestamp`.
  Leave a number a number; use `new Date('col')` for dates, with `->includeTime()` (hh:mm) or `->includeTime(1)`
  (hh:mm:ss) for a date and time.
* **Validation lives in the row**: `ViewRow.validate(name, value, serverValue)` calls `validationError(sentence)`. After
  a failed save, call PHP `validate()` and refresh: the fields draw their own errors.
* **A query does not call `setValue`.** It writes the columns directly. An override of `setValue` runs for a user edit
  and for a Java call, not when the row is loaded.
* **`getViewObject` is not available in the AM constructor.** `setDataSource` indexes the views and then calls `init()`.
* **Array binds** are `View.setBindVarArray`, on Oracle and PostgreSQL (a MySQL database has no array type). For Oracle,
  `type` is a collection type and the array is built by reflection, without the Oracle driver on the framework
  classpath. For PostgreSQL, `type` is the element type and the array is created on the query's connection when the
  query runs.
* **`SqlUtil.nextVal`** works on Oracle and PostgreSQL only; a MySQL database has no sequences.
* **Log through SLF4J.** PHP uses `java('com.distantmelody.framework.skylin.util.Log')`. A failed `eval` is written to
  the PHP error log and to that logger. `LOG_PATH` is a legacy copy of standard output and error.
* **Component ids** may not contain `x`, `X` or `$`.
* **Refresh what changed.** A handler that changes data calls `->refresh()` (or `refreshInRow($row)`) on the components
  that show it. Nothing redraws by itself.
* **Move rows between views with `ViewRow.transfer`**, never by hand.
* **`TabStrip` identifies tabs by heading.** Put a record id in the heading for one tab per record.
* **Java classes under `APPLICATION_PACKAGES` load from `bin/`** in the JVM working directory and reload for new screen
  instances when their `.class` files change. Everything else needs a JVM restart.
* **Each AM class has its own class loader.** Two AM classes each load their own copy of the application classes, so
  static fields are not shared between them and an object made under one is not an instance of the same class under
  the other. A class with static fields that every AM must share goes in a package outside `APPLICATION_PACKAGES`,
  so the JVM's own class loader loads it once; it then needs a JVM restart to change and must not use application
  classes.
* **On MySQL, bind a date as text** (`setBindVar("from", String.class, day.toString())`) unless the JVM runs in UTC.
  The connection is forced to UTC, so a `Timestamp` bind is moved by the JVM's offset; reading a date column keeps
  the stored wall-clock time.
* **One request per session runs at a time**, in no guaranteed order. A JVM restart resets every session.

## Where the reference code is

| Topic | Read |
|---|---|
| Application, child applications, push / pop, `register` | `php/skylin/Application.php` |
| Context, ids, refresh, classes, styles | `php/skylin/Component.php` |
| Closures to handler strings | `php/skylin/Expression.php`, tests in `php/tests/expression.php` |
| Fields, links, text areas, escaping | `php/skylin/TextField.php` |
| Containers and lists | `php/skylin/Group.php`, `TipGroup.php`, `Iter.php`, `Grid.php`, `ModalPanel.php`, `TabStrip.php`, `Splitter.php` |
| Tables | `php/skylin/Table.php`; copying rows in `php/skylin/skylin-postcontent.js` |
| Files: upload, download, drop area | `php/skylin/File.php`, `FileArea.php`, `file-upload-worker.js`, `java/.../skylin/services/builtin/FileUpload.java` |
| Lists of values | `php/skylin/Lov.php`, `ChoiceLov.php`, `SearchLov.php`, `java/.../lov/Lov.java` |
| Templates | `php/skylin/Template.php` |
| Response messages | `php/skylin/Response.php`, `php/skylin/skylin-precontent.js` |
| Page entry, URL forms | `php/skylin/entry/index.php`, `php/skylin/InitRequest.php` |
| Bridge (PHP side) | `php/skylin/bridge/java.php`, `BridgeConnection.php`, `BridgeSessionHandler.php` |
| Views, rows, edit views | `java/src/main/java/com/distantmelody/framework/skylin/View.java`, `ViewRow.java`, `EditView.java`, `EditViewRow.java` |
| Application modules, messages, connections | `java/.../skylin/AM.java`, `AMContainer.java`, `SkylinClassLoader.java` |
| Security | `java/.../skylin/SecurityContext.java`, `SecurityProvider.java`, `security/` |
| Startup and configuration | `java/.../skylin/server/Server.java`, `DatabaseConnector.java` |
| Bridge (Java side) | `java/.../skylin/bridge/BridgeListener.java`, `BridgeConnection.java`, `BridgeSession.java` |
| Services | `php/skylin/entry/rest.php`, `java/.../skylin/services/` |

`java/...` is `java/src/main/java/com/distantmelody/framework`.

## Verifying

* `mvn test` runs the Java bridge tests.
* `php php/tests/expression.php` and `php php/tests/response-framing.php` need only PHP with `mbstring`.
* `php php/tests/application-name.php`, `php php/tests/loopback-address.php`, `php php/tests/request-origin.php`,
  `php php/tests/components.php` and `php php/tests/session-id.php` need only PHP.
* `php php/tests/session-renew.php` needs `php-cgi` next to `php` (it runs itself with it, for the response headers).
* `php php/tests/version.php` needs PHP with `simplexml`. It checks that `SKYLIN_VERSION` in `php/skylin/Version.php`
  is the pom version; a release bumps both.
* `php php/tests/socket-path.php` needs only PHP. It checks that the PHP bridge computes the same socket path as
  `BridgeListener.bridgeSocketPath` for every OS.
* `php php/tests/bridge-roundtrip.php` needs a running JVM.

## Working on this repository

* Java sources are in `java/src/main/java`, the web files in `php/`. The `skylin-web` zip is `php/` without
  `php/tests`.
* Files under `php/skylin/dependencies` are third-party libraries with their own licenses.
* When framework behaviour changes, update the matching section of the docs above.
