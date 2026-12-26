# Building a screen

A screen is one PHP file that builds a component tree, usually backed by a Java application module (AM) with views.
This guide builds up from a static screen to search, edit, drill-down and client-side behaviour. The examples use a
made-up application in the package `com.example.app`.

How the pieces fit together is in [architecture.md](architecture.md). Setup is in [running.md](running.md).

## Where the files go

```
<document root>/
  index.php, rest.php, restless.php, skylin/        from the skylin-web zip
  applications/
    customers/search/search.php                     screen "customers/search/search"
    customers/detail/detail.php                     screen "customers/detail/detail"
    customers/detail/template/notes.html            a template used by that screen

<JVM working directory>/
  FrameworkParams.cnf, CustomParams.cnf
  bin/com/example/app/web/customers/search/am/SearchAM.class
  bin/com/example/app/web/customers/search/vo/CustomerList.class
```

* The screen path is the file path under `applications/` without `.php`. `index.php?customers/search/search` and
  `index.php?application=customers/search/search` open it. A path may use only letters, digits, `_` and `/`, and the
  file must resolve inside `applications/` (a symlink that points outside it is refused), so name screen files and
  folders with those characters.
* A convention that works well: one folder per section, one folder per screen, and a Java package
  `com.example.app.web.<section>.<screen>` split into `am` (application modules), `vo` (views and rows) and `lov`
  (list classes). Code shared by a section goes in `web.<section>.shared`, code shared by everything in `web.shared`.
* Java classes under a package listed in `APPLICATION_PACKAGES` are loaded from `bin/` and can be replaced while the JVM
  runs (see [running.md](running.md#changing-code-while-it-runs)).
* `$this->getDir()` is the folder of the screen file relative to the document root (`applications/customers/search`).
  Assets that several screens share are easier to keep at a fixed path from the document root.

## 1. A static screen

`applications/hello/hello.php`:

```php
<?php
$this->setTitle('Hello');                 // browser title; set on the screen the URL opens
$title = new TextField();
$title->setValue('Hello, world');
$this->add($title);

$button = new Button();
$button->setText('Say hi');
$button->setActionE(function () { Response::info('Hi'); });   // a message box
$this->add($button);
?>
```

* `$this` is the `Application` being built. Add components with `add()`; it returns the component it was given, so
  `$this->add(new Group())->addClass('toolbar')` works.
* `setValue('text')` shows a constant. `new Label('text')` is the plain caption component. The constructor needs that
  text. A label has no `setValueE`; a method it does not have is forwarded to the application and does not change the
  caption. A note whose text changes is a `TextField`.
* Open it with `index.php?hello/hello`. A plain reload of the page keeps the screen that is in the session. Append `!`
  (`index.php?hello/hello!`) to build it again from the file.

### Look: a stylesheet and classes

* `$this->setCss('applications/app.css')` on the screen the URL opens links one stylesheet after `skylin/skylin.css`, so
  its rules win at equal specificity. The path is relative to the document root. The file's modification time is added
  as `?v=`, so an edited file is picked up on the next page load. `setIcon`, `setTitle` and `setHead` work the same way.
  The first application rendered on the page decides; later ones do not replace the values.
* `addClass('name')` adds a class next to the framework's own class (`sky-group`, `sky-label`, `sky-RoTextField`,
  `sky-button`, ...). Every class of the framework starts with `sky-`, so an application's classes (and a library's in
  a `Template`) do not meet them; leave that prefix to the framework. Anything but letters, digits, `_`, `-` and spaces
  is dropped. Use classes for the look and keep `setStyle` for layout
  that belongs to one screen.
* An inline `style` cannot be overridden from a stylesheet without `!important`. Several components write inline
  styles of their own (for example the tab panels of `TabStrip` have `overflow:hidden`, and table cells have their
  pixel widths).
* `Label` and read-only `TextField` render `div.sky-label` / `div.sky-RoTextField`: the container's font size, no wrapping,
  ellipsis.
  Hovering a read-only `TextField` whose text is clipped (cut off or ellipsized) shows the whole text in a tooltip at the
  pointer, above it when there is no room below. A field whose text fits, or that does not clip (`overflow: visible`),
  shows none.

### A fixed bar and a scrolling body

A screen whose top bar must stay visible while the rest scrolls needs a height chain from the container down to the
body. With your own classes:

```css
.screen-root { display: flex; flex-direction: column; height: 100%; overflow: hidden; }
.screen-root > .screen-root { flex: 1 1 0; min-height: 0; }
.screen-bar  { flex: none; }
.screen-body { flex: 1 1 0; min-height: 0; overflow: auto; }
```

```php
$this->addClass('screen-root');                 // the application's own div
$page = $this->add(new Group())->setId('page');
$page->addClass('screen-root');
$bar = $page->add(new Group())->addClass('screen-bar');
$body = $page->add(new Group())->addClass('screen-body');
```

* The container of the application must have a definite height (for example an absolutely positioned tab panel).
* An application that has another application pushed on top of it renders a wrapper div with its own classes
  (`Application::render`), so `screen-root` on the application below keeps the chain intact.
* When both the bar and the body need the same row, put them in a `Group` with `noTag()` (no div of its own) and
  `setPropE('row', ...)`, so they stay direct flex children of the page.

## 2. A screen with data

### Java: a view and an application module

```java
package com.example.app.web.customers.search.vo;

import com.distantmelody.framework.skylin.AM;
import com.distantmelody.framework.skylin.View;

public class CustomerList extends View
{
    public CustomerList(AM am)
    {
        super(am);
        setQuery("select customer_id, name, city, created_at from customers"
            + " where (:name is null or name like :name)"
            + " order by name limit :max_rows");
        setRowType(CustomerRow.class);           // optional: a ViewRow subclass with behaviour
    }
}
```

```java
package com.example.app.web.customers.search.am;

import com.distantmelody.framework.skylin.AM;
import com.example.app.web.customers.search.vo.CustomerList;

public class SearchAM extends AM
{
    public SearchAM()
    {
        new CustomerList(this);                  // views are created in the constructor
    }

    public void search(String name)
    {
        CustomerList list = (CustomerList) getView("CustomerList");
        list.setBindVar("name", String.class, name == null ? null : "%" + name + "%");
        list.setBindVar("maxRows", Integer.class, 500);
        list.executeQuery();
    }
}
```

* Binds are `:snake_case` in the query and camelCase in `setBindVar` (`:max_rows` is `maxRows`). A bind used twice is
  set by one `setBindVar` call. `setBindVar` throws when the view has no bind of that name.
* Columns become camelCase too: `customer_id` is `customerId`, `created_at` is `createdAt`.
* The view's name is the class's simple name: `getView("CustomerList")`.
* When `setDataSource` runs (from `addAM` in PHP), every view generates its column metadata and its `init()` runs, then
  the AM's `init()`. A query does not run by itself: call `executeQuery()` where it makes sense (in `init()` for a list
  that shows at once, or from a search method).
* After the screen file has run, every AM it added gets `finalInit()`, once. By then all AMs of the screen exist and
  have their datasource, so work that needs another AM of the screen goes there instead of `init()`. An AM created
  outside a screen (no `addAM`) gets `finalInit()` at the end of `setDataSource`.
* The SQL dialect is the database's. Skylin passes the query to JDBC after replacing the binds with `?`.

### PHP: attach the AM and show the rows

`applications/customers/search/search.php`:

```php
<?php
$this->addAM('am', 'com.example.app.web.customers.search.am.SearchAM', 'main');   // 'main' is a datasource name

$list = $this->add(new Iter());
$list->setId('results');
$list->setViewE(function () { return $this->a()->getAM('am')->getView('CustomerList'); });

$line = $list->add(new Group());
$line->setStyle('display:flex;gap:8px');
$line->add(new TextField('name'));          // bound to the column "name" of the Iter's row
$line->add(new TextField('city'));
?>
```

* `new TextField('col')` reads `$this->r()->getValue('col')`. It is editable when the row says the column is updateable
  (`ViewRow.isUpdateable`), and its input type comes from the row (`getHtmlInputType`: `number` for a number column).
* `Iter` renders its children once per row, with that row as the context row. `setViewE` returns a view, `setRowsE` a
  list of rows, `setView` / `setRows` take them directly.
* Use `Iter` for a list only. A screen that shows one row (a detail form, a criteria row) binds a `Group` with
  `setPropE('row', ...)` returning `getFirst()`, with `noTag()` when it should add no element. An `Iter` over a one-row
  view adds nothing.
* `getAM()` with no name is the first AM the screen added.
* The datasource name is one registered at startup (see [configuration.md](configuration.md#datasources)).

### Handlers

Handlers are stored as code strings and run with `eval`, with `$this` being the component they are on. Every setter whose
name ends in `E` takes a string or a closure; a closure is turned into the text of its body at once
(`skylin/Expression.php`).

```php
$button->setActionE(function () {
    $this->a()->getAM('am')->search((string) $this->r()->getValue('name'));
    $this->com('results')->refresh();
});
// the same handler as a string:
$button->setActionE('$this->a()->getAM("am")->search((string) $this->r()->getValue("name")); $this->com("results")->refresh();');
```

Here the button sits on a form row (see section 3), so `$this->r()` is that row and `name` is what the user typed.

The rules:

* **A handler is static code.** Never build a handler string from request input, database values or other runtime data
  (no `'... "' . $id . '" ...'`). Read data when the handler runs: `$this->r()`, `$this->c('name')`, the AM.
  Assembling a string from developer constants (a column name, a method name) while the screen is built is fine.
* **A closure may use** `$this`, superglobals and variables it assigns itself. It may not have parameters, `use (...)`,
  static variables, `fn`, nested closures or functions, `__DIR__` / `__FILE__` / `__LINE__` and similar, variable
  variables, or variables of the surrounding code. Only one closure per line. A refused closure throws an exception
  naming the file, the line and the reason.
* **Inside a handler:** `$this->a()` is the application, `$this->r()` the context row, `$this->c('name')` a context value
  (a property set with `setProp` on this component or an ancestor), `$this->s()` the security context,
  `$this->com('id')` a component of the same application, also written `$this->id`. `com()` finds a component once it
  has been rendered.
* **Setters without `E` take a value, never code.** `Button::setText`, `Component::setTitle` (the tooltip of a
  `Button` or an `Image`; other components do not draw it),
  `SearchLov::setTextStyle`, `Button::setImage` and the other text setters keep the text as it is. `setRendered`,
  `setEditable`, `Splitter::setClosed` and the other flag setters take `true` or `false` (also as `'true'`, `'false'`,
  `1`, `0`) and throw on anything else; `setMinDec` takes a whole number. For a value that is worked out, use the
  `E` variant.
* `Application::register('name', 'code')` adds a function to an application, called as `$app->name(...)`. Its code is
  always a string, because it reads the call's arguments from `$arg`, which a closure cannot do.
* Named functions do not belong in a screen file: the file runs once per screen instance, and a second instance would
  declare the function again. Put logic in Java or in a PHP class.

### Reaching a component or a view by name

A component of the application reads as a property: `$this->results->refresh()` is
`$this->com('results')->refresh()`. Like `com()`, it finds a component once the component has rendered, and only
within the same application, so it is for handlers rather than for the screen file.

A view of the screen's first AM reads as a property too: `$this->CustomerList` in a handler, or
`$this->getAM()->CustomerList` in the screen file.

1. `Component::__get($name)` and `Application::__get($name)` return the component of the application with that id.
   When there is none, they forward to the first AM.
2. The AM is a `java` proxy. A property read sends a call to the method `name` with no arguments.
3. `AM` has no method `CustomerList`, so the JVM asks `AM.handleVirtualMethodCall`, which returns the view with that name.

The same fallback works further down: `$view->name` is the column `name` of the current row, `$row->name` is a column
of the row, and `$am->role()->ADMIN` asks `userInRole("ADMIN")`. A public method with the same name wins, and a name that
matches nothing logs `could not find method` and returns null. A second AM is reached by name:
`$this->a()->getAM('other')->SomeView`.

A component id hides a view with the same name: once a component `CustomerList` has rendered, `$this->CustomerList` is
that component. Give components ids that are not view names, or reach the view through `$this->getAM()->CustomerList`.

### A view whose rows are built in code

A view does not need a query. Declare the columns and create the rows:

```java
public class StatusList extends View
{
    public StatusList(AM am)
    {
        super(am);
        setColumnNames("code", "label");
        setColumnTypes(String.class, String.class);
    }

    @Override
    public void init()
    {
        add("A", "Active");
        add("S", "Suspended");
    }

    private void add(String code, String label)
    {
        ViewRow row = newRow();
        row.setValue("code", code);
        row.setValue("label", label);
    }
}
```

* Fill the rows from a method on the AM (`clear()`, then `newRow()` and `setValue` for each), or in an `executeQuery()`
  override when the rows depend on the owner row of a linked view (`getLinkedView` calls `executeQuery()` when it creates
  the view).
* With no query, `executeQuery()` returns before it clears anything, so rows built in code stay. Do not add an empty
  `executeQuery()` override for that.
* `setColumnTypes` takes `View.string` (`String`), `View.number` (`BigDecimal`), `View.date` (`Timestamp`) or any other
  class.
* `getValue` / `setValue` are the normal accessors. `getValueInternal` / `setValueInternal` bypass an override of
  `getValue` / `setValue` in a row class.
* A query writes each column straight into the row. It does not call `setValue`. An override of `setValue` runs for a
  user edit and for a Java call, and does not run when the row is loaded. On an `EditViewRow`, `setValueInternal`
  returns without marking the column when the new value equals the current one, and code after `super.setValue` still
  runs. Read the previous value before `super.setValue`.

## 3. Search form and results table

The pattern for "criteria on top, results below":

* A **form view** with columns and no query holds the criteria: one row, created in its `init()`. Bind the fields to
  it with `new TextField('col')`, `new Date('col')`, `new ChoiceLov('col')`, `new SearchLov('col')`. `setProp('row', $row)`
  keeps that object. When the view is cleared and filled again, bind with `setPropE('row', ...)` returning `getFirst()`,
  on a `Group` with `noTag()` when several parts of the page share the row.
* That row lives as long as the screen. Load new values into it with `setValue` (or `setValueInternal`), not with
  `clear()` and `newRow()`.
* A **list view** whose query has optional binds: `(:x is null or t.col = :x)`.
* The search button calls a method that validates the criteria, sets the binds and runs the query, then refreshes the
  table.

```java
public class SearchForm extends View
{
    public SearchForm(AM am)
    {
        super(am);
        setColumnNames("name", "city", "createdFrom");
        setColumnTypes(View.string, View.string, View.date);
        setLov("city", CityLov.class);           // see "Lists" below
    }

    @Override
    public void init()
    {
        newRow();
    }
}
```

```php
<?php
$this->addAM('am', 'com.example.app.web.customers.search.am.SearchAM', 'main');

$form = $this->add(new Grid(2, 3));              // 2 columns, 3 rows, filled in the order children are added
$form->setProp('row', $this->getAM('am')->getView('SearchForm')->getFirst());
$form->setColStyle(0, 'padding-right:8px');
$form->add(new Label('Name'));
$form->add(new TextField('name'));
$form->add(new Label('City'));
$form->add(new ChoiceLov('city'));
$form->add(new Label('Created from'));
$form->add(new Date('createdFrom'));

$search = $this->add(new Button());
$search->setText('Search');
$search->setActionE(function () {
    $this->a()->getAM('am')->search();       // reads the criteria from the form row in Java
    $this->com('results')->refresh();
});

$table = $this->add(new Table());
$table->setId('results');
$table->setViewE(function () { return $this->a()->getAM('am')->getView('CustomerList'); });
$table->setContent('name', new TextField('name'), 200, new Label('Name'));
$table->setContent('city', new TextField('city'), 120, new Label('City'));
$table->setContent('createdAt', new Date('createdAt'), 110, new Label('Created'));
$table->setPageSize(25);
?>
```

* `Table::setContent(name, component, widthInPixels, headerComponent)` adds a column. Each column has one component,
  rendered once per row.
* Header sorting works for a column whose cell is bound to a view column (`new TextField('col')`, `Date`, `ChoiceLov`);
  for any other cell use `setSortOn(name, viewColumn)`. `View.setSortableColumns(...)` limits the sortable columns, and
  with no arguments makes none sortable. Number columns sort numerically, every other type by its text.
* A click on a row makes it the view's current row. `afterRowSelectE` runs after that.
  `setEnableUserRowSelectionE('return false;')` turns selection off.
* Report a problem from Java with `info(message)`, `warn`, `error` or `fatal` on the AM. The message box appears when
  the request ends. The message is plain text, never HTML (`<br>` shows as written); `\n` starts a new line.
* Without `setPageSize` the table shows every row on one page (the default is 0).

### Totals, hidden columns and row colours

```php
$total = $table->setFooter('amount', new TextField());
$total->setValueE(function () { return $this->a()->getAM('am')->getTotal(); });   // setValueE makes it read-only

$table->setColRenderedE('branch', function () { return $this->a()->getAM('am')->showsBranches(); });

$table->setRowStyleE(function () { return $this->r()->getStatus() == 'F' ? 'color:#b00000' : ''; });
$table->setCellStyleE(function () {
    return $this->c('col') == 'amount' && $this->r()->getAmount() < 0 ? 'color:#b00000' : '';
});
```

* `setFooter(name, component)` adds a line under the rows with the component in that column, and returns the
  component. It renders in the table's context, with no row, so a total comes from Java or from a value the handler
  works out. Refresh the table after a change that moves the total.
* `setColRenderedE(name, code)` hides a whole column, heading, cells and footer. It runs once per render, with no row.
* `setRowStyleE` runs for each row, with the row as `$this->r()`, and goes on the row as an inline style. Use the text
  colour or a border: the selected and hover colours are a background on the same element, and a background in the
  row style hides them. The handler has no row number; alternate colours from a value of the row (for example
  `row_number() over (order by ...)` in the query).
* `setCellStyleE` runs for each cell, with the row as `$this->r()` and the column name as `$this->c('col')`.

### A table that scrolls inside itself

By default a table is as tall as its rows, and the page scrolls. A table with a height scrolls its rows inside itself
instead, under headings that stay in place:

```php
$table->setFrozen(6);       // the first six columns stay put when the rest scroll sideways
$table->fillHeight();       // the rows take the height left on the page, at least 150 pixels (fillHeight(300): 300)
// or a fixed height: setHeight(400) for pixels, or any CSS height, setHeight('60vh'), setHeight('calc(100vh - 220px)')
```

* `fillHeight` measures from where the rows start to the bottom of the window, or of the nearest scrolling element
  around the table (above its bottom padding), less the table's paging. It is measured again when the window is resized.
* A frozen table with a height has one vertical scrollbar, right of the columns that scroll sideways; both halves
  follow it, and the mouse wheel over either half scrolls them. Its sideways scrollbar stays in view under the rows,
  where without a height it is at the bottom of the whole table.
* A table that is not frozen scrolls its rows with the browser's own scrollbar, at the end of its columns. When the
  table is wider than the page, that scrollbar is out of view until the columns are scrolled sideways to the end; the
  mouse wheel over the rows still scrolls them. Freeze the first columns, or keep the table narrower than the page, to
  keep the vertical scrollbar in view.
* A refresh keeps where the table was scrolled to, down and sideways.
* The two halves of a frozen table lay out their rows separately. A cell whose text wraps makes its row taller in its
  own half only, and the rows no longer line up; keep the cells of a frozen table to one line.

### Copying rows

A user who selects rows of a table with the mouse and copies them gets the rows, ready to paste into a spreadsheet,
a mail or a chat. The screen needs nothing for it.

* A selection that reaches over more than one cell copies every row it touches, whole, as tab-separated text (a row
  per line) and as an HTML table. The heading and the footer come along when the selection touches them.
* A cell gives the text it shows, the value of a text field, the chosen option of a list and `Y` or `N` for a
  checkbox. A password field gives nothing.
* The two halves of a frozen row are one row.
* A selection inside one cell, or in a field, copies as the browser does. Text outside the tables is left out, and so
  are tables that are not shown (another tab, a closed `ModalPanel`).

## 4. Lists: ChoiceLov and SearchLov

`ChoiceLov` (a drop-down) and `SearchLov` (a key field with a popup) read a linked view of the row named `<column>_lov`.

```java
package com.example.app.web.customers.search.lov;

import com.distantmelody.framework.skylin.AM;
import com.distantmelody.framework.skylin.lov.Lov;

public class CityLov extends Lov
{
    public CityLov(AM am)
    {
        super(am);
        setQuery("select city, country_name as city_country from cities order by city");
        setDisplayColumns(new String[]{"city", "cityCountry"}, new String[]{"City", "Country"}, new int[]{150, 150});
        setUserFilterColumns(new String[]{"city"}, new String[]{"City"});
    }
}
```

* `View.setLov("city", CityLov.class)` on the form view registers the list for the column `city`. Arguments after the
  class are not read, so a list cannot be mapped to a column of another name.
* The list's key column has the same name as the form column (`city`). Choosing a row stores that key.
* `row.getLov("city")` in Java returns the row's list, and creates and runs it the first time.
* An editable `ChoiceLov` shows an empty option only while the value matches none of its rows; once the user picks a
  row, there is no way back to empty. When "any" is a choice, make it a row of the list
  (`select '*' as city, 'All' as city_country from dual union all select city, country_name from cities`), start the
  form row on `'*'`, and have the search read `'*'` as no filter.
* **Choosing a row also copies every other column the two share.** `Lov.selectRowSetOtherValues` copies each column of
  the chosen list row onto the form row where the names match. Use it for a description beside an id. Name such columns
  for the list (`cityCountry`), not something generic like `description`, so two lists on one row do not write into
  the same column. Clearing the key clears the shared columns.
* `ChoiceLov` option text is the display columns joined by the separator (a space; `setSeperator` changes it).
* Both lists write labels, values and the separator as text: HTML in them shows as written.
* `SearchLov` shows the key in a text field with a search button. `setUserFilterColumns` adds filter boxes above the
  popup rows; typing there filters in the browser. A filter on a number column takes only what a number can have, as a
  `TextField` on one does. In-list validation is on by default
  (`Lov.doInListValidation()`): a typed value that is not in the list is refused with "Value not in list", and an empty
  value is kept. Turn it off per field with `setInListValidationE('return false;')`.
* `setAfterLovSelectE(...)` is `afterValueChangeE`: typing a key and leaving the field runs the same path as a click in
  the popup. It returns nothing, so do not chain after it.
* The popup redraws only the `SearchLov`. Refresh the description field yourself:

  ```php
  $cell = $form->add(new Group())->setStyle('display:flex;gap:8px');
  $lov = $cell->add(new SearchLov('city'));
  $lov->setAfterLovSelectE(function () { $this->com('cityCountry')->refreshInRow($this->r()); });
  $cell->add(new TextField('cityCountry'))->setId('cityCountry');
  ```

* **Binds of a list follow the owner row.** A bind of the list's query is linked to the owner row's column of the
  same name (`:country_code` follows `countryCode`), so each row of a table can have its own list. The list runs again
  when a linked value changes.

## 5. Editing: rules, errors and save

### Where values go

`ViewRow.setValueFromFrontEnd` stores what the user typed:

1. An empty string becomes null.
2. A number column (`BigDecimal`) is parsed first. Text that is not a number is refused with "Invalid number" and the row
   keeps its old value. `1e2` is a number (100); `1.5.2` and `12abc` are not.
3. `validate(name, value, false)` runs. A `validationError` there refuses the value.
4. The value is stored, then `validate(name, value, true)` runs. A `validationError` there is shown on the field and the
   value stays.

Put business rules in the second call, so a bad but storable value is still on the page when it is drawn again. Use the
first call only for what the column cannot hold.

`Date` parses `dd-MMM-yyyy` itself; a value it cannot parse is refused with "Invalid Date Format" and never reaches the
row. With `includeTime()` it parses the date and `HH:mm` (`HH:mm:ss` with `includeTime(1)`), and refuses with
"Invalid Date and Time Format".

### A check box

`Checkbox` writes one value when it is checked and another when it is not. Unless it sets its own, it takes them from
the type of its column (`ViewRow.getCheckboxValues`):

| Column | Checked | Unchecked |
|---|---|---|
| `Boolean` (the driver reports `java.lang.Boolean`, as for a PostgreSQL `boolean`) | `true` | `false` |
| A number (`BigDecimal`), which includes MySQL `BOOLEAN` and `TINYINT(1)` | `1` | `0` |
| Any other, and a check box bound to no column | `'Y'` | `'N'` |

`setOnOff($on, $off)` sets the two values for one check box, such as `(new Checkbox('status'))->setOnOff('A', 'I')`.
The box is checked when the value is the on value: numbers compare as numbers, anything else must be identical. A value
that is neither, such as null, shows unchecked, and a click writes the on value.

### A choice that does not change its column

A field can pass the user's value somewhere other than its column. An example is a drop-down that opens a
confirmation, where the column must keep its value until the change is confirmed:

```java
public class ScopeFormRow extends EditViewRow
{
    public ScopeFormRow(View view) { super(view); }

    @Override
    public void setValue(String name, Object value)
    {
        super.setValue("scope".equals(name) ? "pendingScope" : name, value);
    }
}
```

* `setValueFromFrontEnd` ends in `setValue`, so the user's choice lands in `pendingScope`. Java code that sets the real
  column calls `setValueInternal("scope", ...)`.
* The field's `afterValueChangeE` reads and clears the pending column, then refreshes the field or its container. The
  browser keeps showing the option the user picked until that refresh draws the stored value. A page reload draws the
  stored value too, so a confirmation that was never finished leaves nothing changed.
* For one field only, `TextField::setValueUpdateE(code)` replaces the update step. The default is
  `return $this->r()->setValueFromFrontEnd($this->c("col"),$this->getCurrentValue());`. The code returns an array:
  the value was accepted, and an error text (null when there is none).

### Rules in the row

```java
public class CustomerRow extends EditViewRow
{
    @Override
    public void validate(String name, Object value, boolean serverValue)
    {
        if (serverValue && name.equals("email") && value != null && !value.toString().contains("@"))
        {
            validationError("Enter a valid e-mail address");
        }
    }
}
```

* `validationError(sentence)` throws `ValidationException`. Read the sentence back with
  `getCurrentValueValidation(column)`, which runs `validate` on the stored value and returns the sentence or null.
* `EditViewRow.concatValidationErrors(separator)` joins the sentences of the editable columns.
* `View.setEditableColumns(...)` and `setNotEditableColumns(...)` decide which columns are updateable.
  `setReadOnly(true)` makes every column read-only.

### The `validate()` idiom in PHP

```php
$save->setActionE(function () {
    if (!$this->a()->getAM('am')->save())
    {
        validate();
    }
    $this->com('page')->refresh();
});
```

* `validate()` (defined in `skylin/InitRequest.php`) sets a flag for the current request. While it is set, every editable
  `TextField` (single or multi-line), `Date` and `ChoiceLov` that renders asks its row for
  `getCurrentValueValidation(col)` and, when there is a sentence, draws a red frame with the sentence as tooltip
  (`sky-TextField_tip sky-error`, `data-tip`). The same frame appears straight after a typed value or a choice that the row
  refuses, and goes away with the next change.
* So a failed save just draws the page again. The typed values come from the row, the refused fields carry their error,
  and a message line can show the joined sentences. `Checkbox` draws no error mark; show its problems in a message line.
* `save()` here is a method of your AM. A typical one checks `concatValidationErrors` on the row, writes with its own SQL
  or with `EditView.save()`, and returns false when something failed.

### EditView

* An `EditView` records changes. `EditViewRow.setValueInternal` ignores a value equal to the stored one. A different
  value records the column (`isModified(col)`) and calls `markModified()`, which puts the row on `getModifiedRows()` and
  marks the owner row of a linked view too. Rows read by a query start unmodified.
* Modes: `viewMode()`, `editMode()` (the default) and `addMode()`. In view mode nothing is updateable. In add mode a row
  whose id column (`setRowIdCol`, default `id`) has a value is read-only. For a linked `EditView`, the mode of the top
  `EditView` in the owner chain applies.
* `EditView.save()` calls stored procedures: `updateProc("save_customer", "customerId", "name", "#user", "#error")` for
  each modified row and `deleteProc(...)` for each deleted one. An argument is a column name, or `#user` (the user
  name), or an out parameter `#info`, `#warn`, `#error` (shown as a message) or `#out` (`popOut()`). It returns 0 on
  success and -1 on an error. A successful save commits and clears the record of changes.
* `clearChanges()`, `executeQuery()` and `clear()` also clear the record of changes.

### A message line

A message line is an ordinary one-row view that the AM owns. This one is application code, not part of Skylin:

```java
public class MessageView extends View
{
    public MessageView(AM am)
    {
        super(am);
        setColumnNames("message", "messageIsError");
        setColumnTypes(String.class, Boolean.class);
        setReadOnly(true);
    }

    @Override
    public void init()
    {
        newRow();
        setMessage("", false);
    }

    public String getMessage()
    {
        Object value = getFirst().getValue("message");
        return value == null ? "" : value.toString();
    }

    public void setMessage(String text, boolean isError)
    {
        getFirst().setValue("message", text == null ? "" : text);
        getFirst().setValue("messageIsError", Boolean.valueOf(isError));
    }
}
```

In PHP, bind a field to its row (`setProp('row', $this->MessageView->getFirst())` and `new TextField('message')`).
`setReadOnly(true)` only changes `isUpdateable`; `setValue` from Java still writes the row.

### Permissions

* Check the view permission on the first line of the screen file and stop there:

  ```php
  if (!$this->s()->userInRole('CUSTOMER_VIEW')) { $this->add(new Label('Insufficient privilege')); return; }
  ```

* A button that needs more than the screen's own permission stays visible and is disabled:
  `$save->setEditableE(function () { return $this->a()->getAM('am')->userInRole('CUSTOMER_CHANGE'); });`.
  `Button` renders `disabled`, and `Button::click` refuses the click on the server while the expression is false or the
  button is not rendered.
* A Java method that something other than a guarded button can reach checks the permission itself.

## 6. Opening other screens

### In a tab

A portal screen holds a `TabStrip` and registers a function that other screens call:

```php
// the portal (applications/home/home.php)
$this->setProp('home', $this);                 // every component below the portal can reach it as $this->c('home')
$tabs = $this->add(new TabStrip());
$tabs->setId('tabs');
$tabs->setTab('Start', $this->newChildApplication('home/start'));
$tabs->setCloseable('Start', false);

$this->register('openApplication', '$app = $this->newChildApplication($arg[1]);
    for ($i = 2; $i < sizeof($arg); $i = $i + 2)
    {
        $app->setProp($arg[$i], $arg[$i + 1]);
    }
    $this->com("tabs")->setTab($arg[0], $app);');
```

```php
// any screen inside the portal: open a record in its own tab
$link->setActionE(function () {
    $id = (string) $this->r()->getValue('customerId');
    $this->c('home')->openApplication('Customer ' . $id, 'customers/detail/detail', 'customerId', $id);
});
```

```php
// the opened screen (applications/customers/detail/detail.php)
$this->addAM('am', 'com.example.app.web.customers.detail.am.DetailAM', 'main');
$state = (string) $this->getAM('am')->load(trim((string) $this->c('customerId')));
if ($state !== 'OK') { $this->add(new Label('Customer not found')); return; }
```

* `TabStrip` identifies tabs by heading. `setTab` with a heading that is already open replaces that tab's content and
  selects it. Put the record id in the heading to get one tab per record.
* `setTabRenderedE($heading, code)` hides a tab while the code returns false (`$this` is the `TabStrip`). It is checked
  each time the strip renders, so `refresh()` the strip after the answer changes. `changeTab` ignores a hidden tab.
  `setTabEditableE($heading, code)` keeps the tab visible and disables it instead.
* Properties arrive as strings. Validate them in Java and check the permission on the opened screen too.
* The screen file runs once, when the instance is created, so what it reads is a snapshot of that moment.
* `getTopApplication()` compares applications with `==`, which compares objects property by property. A context key such
  as `home` is cheaper and reaches the portal from any depth.

### On top of the current screen (push / pop)

Use push when the second screen is a mode of the first: it covers the screen that opened it and gives it back.

```php
// in the screen below
$button->setActionE(function () {
    $app = $this->a()->newChildApplication('customers/detail/addresses');
    $app->setProp('customerId', (string) $this->r()->getValue('customerId'));
    $app->push($this->a());                  // push is called on the NEW application
});

// in the Back button of the pushed screen
$back->setActionE(function () {
    $this->a()->getBelow()->getAM('am')->reload();   // optional: let the screen below read again
    $this->a()->pop();                               // the screen below is drawn again, this one is destroyed
});
```

* The pushed screen has its own file, AM and components. The one below is not drawn while it is covered and keeps its
  state. `pop()` draws it again from that state, so anything it must read again is read before the pop.

### A dialog over the screen (ModalPanel)

```php
$dialog = $page->add(new ModalPanel());
$dialog->setId('editDialog');
$dialog->addClass('edit-dialog');            // on the inner div (id ..._group); the outer div is .sky-modalDialog
$dialog->setProp('row', ...);
// ... title, fields, a Save and a Close button

$open->setActionE(function () { $this->a()->getAM('am')->prepareEdit(); $this->com('editDialog')->refreshAndOpen(); });
$close->setActionE(function () { $this->com('editDialog')->close(); });
```

* `open()`, `close()`, `refreshAndOpen()`. A refresh of the page (or of the panel itself) renders it closed; call
  `open()` after the refresh to keep it open. `startOpen()` renders it open the first time.
* `setStyle` on the panel styles the dialog box (the inner div). `skylin.css` gives `.sky-modalDialog > div` a width of
  400px, `margin: 10% auto`, padding and a white background. An inline style wins over all of these, so a dialog with
  its own size and look needs no stylesheet rule.
* Save follows the `validate()` idiom: on failure `validate()` and `refreshAndOpen()`; on success `close()` and refresh
  the page.

#### A dialog whose row is made when it opens

```php
$content = $dialog->add(new Group());       // or a Template
$content->setPropE('row', function () { return $this->a()->getAM('am')->getView('EditForm')->getFirst(); });
$content->setRenderedE(function () { return $this->a()->getAM('am')->isEditing(); });

$open->setActionE(function () { $this->a()->getAM('am')->prepareEdit(); $this->com('editDialog')->refreshAndOpen(); });
```

* `prepareEdit()` may `clear()` the view and create a new row with `newRow()`. The view does not have to keep the row
  object. `refreshAndOpen()` draws the dialog again, so `setPropE` returns the new row, the fields carry its link id,
  and every click after that finds it (see [architecture.md](architecture.md#how-a-component-finds-its-row)).
* Inside the open dialog, refresh the component that has the `setPropE` (or one above it). A field refreshed on its own
  draws the row of its last render.
* Keep the same row only when you call `refreshInRow($row)` on an element drawn earlier. The id is built from the row
  you pass, so it must be the row that element was drawn for. Keep the row and set its values again instead of
  `clear()` and `newRow()`.
* Before the first open the view has no row, and the content would render against the `DefaultRow`. `setRenderedE` on
  the content leaves only a hidden `div` until the open handler's refresh draws it.

## 7. Rows in tables and lists

### A different control for each row

A table column has one component. When the control depends on the row, the cell is a `Group` that holds one component
per kind, each rendered only on the rows it applies to:

```php
$value = new Group();
$choice = $value->add(new ChoiceLov('settingValue'));
$choice->setRenderedE(function () { return $this->r()->isChoice(); });
$number = $value->add(new TextField('settingValue'));
$number->setRenderedE(function () { return $this->r()->isNumber(); });
$table->setContent('value', $value, 300, new Label('Value'));
```

* Several components can be bound to the same column; only the rendered one is on the page for a row. A component that
  is not rendered leaves an empty hidden `div`.
* The row class answers the questions (`isChoice()`), so the screen does not need to know the kinds.
* `getHtmlInputType(col)` answers `number` for a `View.number` column and `text` otherwise, so the same `TextField` is
  a number field on one row and a text field on another when the row class overrides it.

### Details on hover (TipGroup)

A `TipGroup` is a `Group` with a tooltip made of components. While the pointer is over the group, the tooltip shows
next to the pointer in the same black box as the other tooltips, and follows it; it hides when the pointer leaves.

```php
$details = new Group();
$details->add(new Label('Last payment'));
$details->add(new TextField('lastPaymentDate'))->setEditable('false');
$details->add(new TextField('lastPaymentAmount'))->setEditable('false');

$cell = new TipGroup();
$cell->add(new TextField('merchantName'));
$cell->setTooltip($details);
$table->setContent('merchant', $cell, 200, new Label('Merchant'));
```

* The tooltip renders with the group, on the group's row, so in a table each row shows its own values. It stays on the
  page (hidden) and is a live component: `refresh()` it, or the `TipGroup`, when its data changes.
* The box ignores the pointer, so what it holds is for reading; put buttons and links in the group, not the tooltip.
* Components in the box keep the size they have elsewhere. While the box shows, a cut-off read-only field in the group
  does not also show its text in the plain hover box.
* Over nested `TipGroup`s the innermost one with a tooltip to show wins. A tooltip that is not rendered
  (`setRenderedE`) shows nothing, so it can depend on the row.
* `setTooltip(null)` removes the tooltip. A `TipGroup` cannot be `noTag()`: the pointer hovers its element.

#### Rendering the tooltip on hover

A tooltip whose data is costly to load for every row can wait until someone looks at it. `deferTooltip()` leaves the
tooltip out of the page; when the pointer rests on the group (200 ms), the box shows "Loading..." and the browser asks
the server to render it on that row (a POST of `tipGroup=<group id>` to `skylin/TipGroup.php`).

```php
$cell = new TipGroup();
$cell->add(new TextField('cardNo'));
$cell->setTooltip($binDetails)->deferTooltip();
$cell->setOnDeferredRenderE(function () { $this->r()->loadBinDetails(); });
```

* `setOnDeferredRenderE` runs on the server just before each deferred render, with the group's row in its context like
  any handler. Load what the tooltip shows there, or in the getters the tooltip calls; data the list query or the AM
  already loads for every row gains nothing from deferring.
* The rendered tooltip stays in the box until the group is drawn again (`refresh()` of the group, or of the table it is
  in); hovering again shows it without asking. `alwaysReload()` asks on every hover instead (and defers the tooltip,
  so it needs no `deferTooltip()`).
* A group that is not rendered by then, or whose row is gone, gets an empty box, so nothing shows.
* Refresh the `TipGroup` rather than its tooltip: a tooltip that has not loaded is not on the page, so its `refresh()`
  renders it (and loads its data) for nothing.
* Each hover that asks is a request, and one request per session runs at a time: a slow tooltip holds up a click made
  just after it. Keep the query behind it quick.

### Moving a row to another view

Move a row with `ViewRow.transfer(View to)`. It keeps every value and linked view, removes the row from its old view,
gives it the next link id of the new view, adds it at the end, and resets the cached ids of the row and the rows under
it. Assigning the row to another list by hand leaves references and the old link id behind, and a later click looks the
row up by that link id.

* `row.moveTo(otherRow)` puts it before another row of the same view.
* `view.setCurrentRow(row)` selects it (a `Table` draws the current row as selected); `setCurrentRow(-1)` clears it.
* `$this->com('enabledSelect')->focusInRow($row)` focuses the control of one row and scrolls it into view.

### A list nested inside itself

One `Iter` can draw every level of a tree. The row template contains an `Iter` that renders the same template for the
row's children:

```php
$roots = $this->add(new Iter());
$roots->setId('treeRoots');
$roots->setRowsE(function () { return $this->a()->getAM('am')->getView('Folders')->getRows(); });

$node = new Group();
$node->setId('treeNode');
$node->add(new TextField('name'));
$kids = $node->add(new Iter());
$kids->setId('treeKids');
$kids->setRowsE(function () { return $this->r()->visibleChildren(); });   // a method of the row class
$kids->add($node);                                                          // the same template again
$roots->add($node);
```

* An empty child list stops the nesting.
* `refreshInRow($row)` works at any depth, because the element id contains the row's link id chain. Refresh the node
  (`$this->com('treeNode')->refreshInRow($row)`), not its parts separately.
* A linked view gives each row its own child list: `getLinkedView(ChildView.class, "folderId", "parentId")` in a row
  method passes this row's `folderId` to the child view's bind `parentId`. With an odd number of arguments the first one
  is an instance name.

### Files dropped on an area (FileArea)

`FileArea` takes files and folders dragged onto it. Each file becomes a new row of the view: its name in the name column
and its content in the blob column (a `SkylinBlob`).

```php
$area = $this->add(new FileArea('file', 'fileName'))      // blob column, name column
    ->setView($this->getAM()->Attachments)
    ->setStyle('width:310px;height:260px')
    ->afterUploadE(function () { $this->attachmentTable->refresh(); });

$table = $area->setChild(new Table())                    // drawn inside the area; setChild returns the child
    ->setId('attachmentTable')
    ->setView($this->getAM()->Attachments);
$table->setContent('File', new TextField('fileName'), 200);
```

* `setView($view)` or `setViewE(code)` gives the view. With `setChild`, the area draws that component (a `Table` of the
  view); without one it lists the names of the view's rows itself (`sky-file_area_standalone`, 100 by 100 pixels in
  `skylin.css`), and a dropped file shows as a line that turns green once it is stored.
* The browser sends the files one at a time from a web worker (`skylin/file-upload-worker.js`) to
  `restless.php?com.distantmelody.framework.skylin.services.builtin.FileUpload`, in the user's own session. A dropped
  folder sends every file under it. When all files are in, `afterUploadE` runs on the server; refresh what shows the
  view there.
* Rendering the area opens the view to uploads into those two columns (`View.allowFileUpload`) and puts a token for
  that in the page. `FileUpload` takes only requests with the current token, so a view that no `FileArea` has drawn
  takes no uploads, and a request cannot name other columns. The blob column must be a blob (`SkylinBlob`) column;
  otherwise rendering fails.
* **Every render of the area replaces its token.** An upload that is still going when the area renders again (F5, a
  `refresh()` of the area, or a refresh of anything that contains it, such as the whole screen) cannot finish: the file
  being stored completes, the next one is refused, and the area stops sending. The files stored so far stay, and
  `afterUploadE` still runs. Build the screen so that nothing refreshes the area while files may be uploading:
  refresh the list beside it, or the `setChild` component, rather than the area or a container around it. A
  `FileArea` drawn for another view, or for none, withdraws its token from the view it drew before.
* `setEditableE(code)` (or `setEditable('false')`) closes the area: it still draws its child or its list, with the class
  `sky-file_area_disabled` and no token, the browser refuses drops on it, and `afterUploadE` does not run. A render while
  the area is not editable, and a render while its own `setRenderedE` is false, withdraws its token from the view, so
  the server refuses uploads too. The expression is read when the area renders, so `refresh()` the area after the
  answer changes (that also stops uploads in progress, as above). Hiding a container around the area does not reach
  the area, which keeps its token until it renders again; close the area itself with `setEditableE` or `setRenderedE`.
* The rows are new rows of the view in the JVM, nothing more: nothing is written to the database until the view is
  saved. `FileUpload` fills them with `setValue`, which does not call `validate`, so check the name and size of each
  file in the save. Each file passes through PHP and the JVM whole, in memory.

### A file on a row (File)

`File` puts one file into a blob column of the row and its name into a name column, with an upload and a download
button:

```php
$form->add(new File('upload', 'uploadName'));   // blob column, name column
```

* The upload button is disabled, and the server refuses an upload, unless the row says the blob column is updateable
  (`isUpdateable`). On a form view that limits its editable columns, list the blob column in `setEditableColumns`.
  `setEditableE` replaces the check.
* An upload calls the row's `validate` for the name and then the blob (a `SkylinBlob`), shows a refusal as an error
  message, and otherwise sets both columns, then runs `afterValueChangeE`.
* The download button shows while the blob has bytes (`setDownloadRenderedE` changes that). `setUploadText`,
  `setDownloadText` and `setUploadRenderedE` change the buttons.

### Sending a file to the browser

Java makes a link to the bytes and sends it to the page, which loads it in a hidden frame, so the browser saves the
file:

```java
public void exportCsv()
{
    byte[] csv = buildCsv();
    sendMessage("download", new SkylinBlob(this, csv).getUrl("customers.csv"));
}
```

* `Response::download($link)` does the same from PHP.
* The link works once, and is dropped when it is older than ten seconds. It belongs to the user's session.
* The name goes into `Content-Disposition: attachment; filename="..."` as it is: keep `"` and line breaks out of it.
  No content type is sent.

### Rows that open into rows (tree rows)

A `Table` draws child rows under a row whose class returns them from `getTreeLinkedRows`:

```java
@Override
public List<ViewRow> getTreeLinkedRows(String layoutName)
{
    return getLinkedView(OrderLines.class, "orderId", "orderId").getRows();
}
```

* A row with child rows gets a toggle in the first column; a click on it calls `toggleTreeExpanded()` and refreshes
  the table. Each level is indented 20 pixels in the first column. `setTreeExpanded(true)` opens a row from Java.
* `isTreeExpandable` asks `getTreeLinkedRows` for every row at every render, to know whether to draw the toggle. Keep
  it cheap; a linked view runs its query again only when its bind values change.
* Child rows are drawn with the table's columns; the layout name is always `"unnamed"`. For child rows with columns of
  their own, return one holder row instead (its class says it is one). On that row the first column draws a wide
  `Group` holding a nested `Table` of the holder's lines, and the other columns are hidden with `setRenderedE`. The
  nested table is one component for all the rows it is drawn on:
  give it no page size and no sortable columns, and refresh the outer table (see
  [framework-notes.md](framework-notes.md)).

## 8. Templates: layout, look and client-side behaviour

A `Template` is an HTML file with binding points plus your own `<style>` and `<script>`. Use it for a layout and look
that belong to one part of a screen (a dialog, a panel), and for behaviour that happens in the browser alone (expand
and collapse, switching inner tabs), since normal components talk to the server for every click.

**Put regular Skylin components inside a template, and as many as you can.** Every data field, input, check box,
button and drop-down goes into a binding point as a component (`TextField`, `Label`, `Checkbox`, `ChoiceLov`,
`Button`, ...). So does every part that is shown or hidden, as a `Group` with `setRenderedE`, with its own components
inside. Components escape their values, bind to the row, check editability and permissions on the server, and refresh
like the rest of the screen. The HTML keeps only what never changes: the root element, the fixed layout and headings,
the `<style>` and the `<script>`.

```php
$dialog = $modal->add(new Template($this->getDir() . '/template/confirm.html'));
$dialog->setPropE('row', function () { return $this->a()->getAM('am')->getView('ConfirmForm')->getFirst(); });

$warn = $dialog->setCom('warning', new Group())->addClass('warn');       // <skylin_warning>
$warn->setRenderedE(function () { return $this->a()->getAM('am')->needsWarning(); });
$warn->add(new TextField())->setValueE(function () { return $this->a()->getAM('am')->getWarningText(); });
$warn->add(new Checkbox('warningAck'));
$warn->add(new Label('I understand.'));
```

`confirm.html`: `<div id="<skylin_comId>" class="confirm"><style>.confirm .warn { border: 1px solid #e3b4b4 }</style><h3>Confirm</h3><skylin_warning></div>`

A template that belongs to one screen does not have to be reusable. Write its fixed text, sizes and styles straight
into the HTML instead of binding them. String bindings (`setString`, `setStringE`) are for what the browser needs
before any click, such as the starting class of a part that a script opens and closes, and for a template shared by
several screens that needs different text in the same place.

The example below is client-side behaviour: the open and closed state lives in the browser, and the data is still
components.

```php
$page = $this->add(new Template($this->getDir() . '/template/list.html'));

$rows = $page->setCom('rows', new Iter());           // <skylin_rows> in list.html
$rows->noTag();
$rows->setViewE(function () { return $this->a()->getAM('am')->getView('OrderList'); });

$item = $rows->add(new Template($this->getDir() . '/template/item.html'));
$item->setCom('title', new TextField('orderNumber'));
$item->setStringE('open', function () { return $this->r()->getValue('isLatest') === 'Y' ? ' open' : ''; });
$lines = $item->setCom('lines', new Iter());
$lines->noTag()->setViewE(function () { return $this->r()->getLines(); });
$lines->add(new TextField('productName'));
```

`list.html`:

```html
<div id="<skylin_comId>" class="order-list">
<style>.order-list .item .body { display: none } .order-list .item.open .body { display: block }</style>
<skylin_rows>
<script>
(function () {
	var root = document.getElementById('<skylin_comId>');
	root.addEventListener('click', function (e) {
		var head = e.target.closest('.head');
		if (!head || !root.contains(head)) { return; }
		head.closest('.item').classList.toggle('open');
	});
})();
</script>
</div>
```

`item.html`: `<div class="item<skylin_open>"><div class="head"><skylin_title></div><div class="body"><skylin_lines></div></div>`

* The path is relative to the document root (plus `SKYLIN_ROOT`). The file is read when the template is created and
  kept in the session with the component.
* `<skylin_name>` is a binding point (case sensitive). `setCom(name, component)` renders a component there and returns
  it. `setString(name, text)` and `setStringE(name, code)` insert text. A template has no `add()`.
* `<skylin_comId>` (unique per template instance, row and application), `<skylin_amId>` and `<skylin_channel>` (see
  below) are built in. The template
  adds no id of its own: put `id="<skylin_comId>"` on the root element.
* Binding points are replaced with `str_replace`. String bindings are escaped for HTML, which is right in text and
  in attribute values. A string that is HTML written by the developer, or that goes into a `<script>` already encoded
  (`var key = <skylin_apiKey>;` with `json_encode` in `setStringE`), needs `noEscape('apiKey')`; `noEscape()` with no
  name covers every string binding. Show data through components (a `TextField` escapes it); keep the string bindings
  for state the browser needs before any click, such as an initial class.
* Inline `<script>` and `<style>` run and apply when the HTML is inserted. A look that belongs to one template (a
  dialog, a panel) can live in its own `<style>`, with every rule under the root element's class, so it comes and goes
  with the component and the shared stylesheet does not grow. Those rules may style the Skylin components inside the
  template, including over `skylin.css` (for example `.root .sky-label, .root .sky-RoTextField { white-space: normal; }`
  against the cut-off default) and over classes added with `addClass`. `setStyle` on a component
  works as well.
* Every `setCom` component renders each time the template renders, even when the HTML around its binding point hides
  it. To keep the whole template from rendering until it is needed (a dialog before it opens, a row that does not exist
  yet), put `setRenderedE` on the template itself rather than on each component. It then renders only a hidden `div`,
  and its components neither render nor query. Inside a rendered template, a part that depends on the data is a `Group`
  with `setRenderedE` in its binding point, not a string binding that writes `display:none`. A single component keeps
  its own `setRenderedE` for a state of the data, such as a button that only applies when the data allows it
  (the server ignores an action on a component that is not rendered).
* `setEventE('name', code)` plus the JavaScript call `templateEvent('name', '<skylin_comId>', data)` sends an event to
  the server. In the handler, `$this->c('eventData')` is the data.
* For messages that bypass the request cycle (server push, live updates, games), use the template's channel. The
  optional `<skylin_channel>` binding is everything the page needs; a template has one channel, and each row's copy of
  a template has its own:

  ```html
  <script>
  registerChannel('<skylin_channel>', function (message) { /* a string from channelMessage */ });
  wsChannelMessage('<skylin_channel>', JSON.stringify({type: 'move', x: 1}));
  </script>
  ```

  A template without a row talks to the AM of its application:

  ```java
  @Override
  public byte[] receiveChannelMessage(J message, String templateId, ViewRow row)
  {
      // templateId: the template's setId, or its number; row: null here, or the row that passed the message on
      if (row == null) channelMessage(J.fromString("{\"ok\":true}"), templateId);
      return null;
  }
  ```

  A template on a row talks to the row. By default the row passes the message on to its own AM with itself as `row`;
  a row class can handle it instead:

  ```java
  @Override
  public byte[] receiveChannelMessage(J message, String templateId)
  {
      channelMessage(J.fromString("{\"ok\":true}"), templateId);
      return null;
  }
  ```

  * Give the template an id (`setId('board')`) when the AM has to tell templates apart. Without one it has the number
    it got when it first rendered, which is the same each time the application is created. With a channel the id may
    only hold letters other than `x`, digits, `_` and `-` (up to 64). Ids are unique only within an application; the
    channel carries the template's application too, so templates of a child application on rows of the parent's AM
    get their own channels. The handlers do not get it. When a parent's row has to tell a child application's
    template from its own, give one of them an id with `setId`.
  * `receiveChannelMessage` and `receiveChannelBinaryMessage` run on the WebSocket thread, outside the session lock and
    outside any request, so they must not assume a request is running. `messageChannel(channel, message)` sends
    through `restless.php` instead, where `receiveChannelMessage`'s return value is the answer.
  * An AM sends to the templates of its own application. Send to a template without a row from its AM,
    `channelMessage(message, templateId)`, and to a template on a row from the row, `channelMessage(message,
    templateId)`, or from the template's AM, `channelMessage(message, templateId, row)`, which also reaches a template
    on a row of another application's AM. A row sends as its own AM. `channelBinaryMessage` takes the same arguments. They
    go over the WebSocket only and are dropped when the page is not connected. A screen that must not lose messages
    confirms and resends them itself.
  * `registerChannel` replaces the channel's handler, so a template whose script runs again on every render does not
    pile up handlers. `deregisterChannel(channel)` removes it. A message without a handler is dropped.
  * A row's channel is only valid while the row exists: after its view is queried again, messages from the old page
    are dropped until the template renders again. A template on a row of a view outside its AM's views (one created
    after the AM initialized, without a parent row) cannot have a channel.
* For browser-side behaviour, keep its state in CSS classes, render the starting state on the server, and use one
  delegated listener on the root element, so several copies of the template (several tabs, rows) never interfere.

## 9. Details that matter

* **Bind variables only.** Never concatenate user input into SQL. A bind name ends at a space, `)`, `,`, `|`, a tab or a
  line break, so write `:x)` or `:x ` and not `:x;`. A colon outside single quotes always starts a bind name, so write
  casts as `cast(x as text)`, not `x::text`.
* **`LIMIT :max_rows` and `OFFSET :n` work.** Column generation probes the query with `limit 1` / `offset 0` and every
  other `?` replaced by null.
* **Types across the bridge.** Only `String`, `Integer`, `Double`/`Float`/`BigDecimal` and `Boolean` arrive in PHP as
  plain values. `Long`, `Timestamp` and other objects arrive as proxies. A `BigDecimal` arrives as a 64-bit float, which
  is exact for ordinary amounts and for integers up to 2^53.
* **Leave column types alone.** Select a number as a number: the field becomes a number field, right-aligned
  (`sky-number-align`), and a null is drawn blank. Ids with leading zeros (codes, account numbers) stay text.
* **Dates.** Use a date column (`View.date`, a `java.sql.Timestamp`) with `new Date('col')`. JDBC `java.sql.Date`,
  `LocalDateTime` and `LocalDate` columns are mapped to `Timestamp`. The component shows and parses `dd-MMM-yyyy`,
  and its calendar cannot limit or mark days. For a date and time, `(new Date('col'))->includeTime()` shows and parses
  `dd-MMM-yyyy HH:mm`, and `includeTime(1)` `dd-MMM-yyyy HH:mm:ss`; the calendar then picks the time too (hour and
  minute, and a seconds box and slider with 1), each with a box to type in, arrows above and below it that step it by
  one, and a slider. The column is the same `Timestamp`; a value typed without a time is
  midnight. `setActionE` on a `Date` runs on Enter, after the value is read, as on a `TextField`, and not when the
  text is not a date. On MySQL, bind a date as text unless the JVM runs in UTC (see
  [configuration.md](configuration.md#datasourcejson)).
* **Escaping.** `TextField` and `Date` escape their value (`htmlspecialchars`, `ENT_QUOTES | ENT_SUBSTITUTE`, UTF-8)
  wherever they write it, and `Label` and `Button` text, `Group::setText` headings and `Template` string bindings are
  escaped the same way. `noEscape()` on any of them turns that off for text that is HTML written by the developer,
  such as `(new Label('<ul>...</ul>'))->noEscape()`; on a template, `noEscape('name', ...)` turns it off for those
  bindings only. `ChoiceLov` options and read-only label, the `SearchLov` popup and the page title are escaped.
  Attribute values are always escaped, with no opt-out: the `src` of `Image`, `IFrame` and a button image, `IFrame`
  `onload`, `TextField` `placeholder` and `Progress` `value` and `max`. Style expressions are CSS written by the
  developer and are not escaped.
* **Read-only fields.** `TextField::setValue` and `setValueE` set the editable expression to false, and `setValueE` also
  replaces the type expression (number or text, from the value). A link that is not editable renders disabled and
  ignores clicks, so a clickable link is `setValueE(...)`, then `setEditable('true')`, then `link()` and
  `setActionE(...)`.
* **Component ids** must not contain `x`, `X` or `$`. `setId('extras')` throws.
* **`Group::add` takes its argument by reference.** `add(new Label('a'))` works; PHP raises a notice, which
  `InitRequest.php`'s error level hides. `Grid::add` takes it by value.
* **`Grid(x, y)`** renders `x * y` cells and fills them in the order children are added. Missing children leave empty
  cells; children beyond `x * y` are not rendered.
* **An `Iter` or a `Group` with `noTag()`** has no element of its own, so refresh its parent, not the component.
* **Unicode.** Write text as it is, in UTF-8 files without a BOM. No `htmlentities`, no `utf8_encode`. Java
  `String.length()` counts UTF-16 code units (an emoji counts 2); PHP `strlen()` counts bytes.
* **Cost.** Every component asks the JVM for values when it renders, and each call is a round trip. A table with
  hundreds of rows and many columns renders noticeably slower than one page of 25.

## 10. Trying it out

* A PHP change needs no build: open a new instance of the screen (`index.php?path!`, or a new tab in a portal).
* A Java class under `APPLICATION_PACKAGES` is picked up when a new AM instance is created after the `.class` file in
  `bin/` changed. Instances that are already open keep their classes.
* A failed `eval` is written to the PHP error log and to SLF4J. `LOG_PATH` still copies standard output and standard error
  into `backend_out` / `backend_errors`; those files are the legacy copy.
* The endpoints are plain POSTs, so `curl` with a cookie jar can drive a screen: `change=<field id>` with
  `value=<text>` to `skylin/TextField.php`, `click=<button id>` to `skylin/Button.php`, and the other actions listed in
  [architecture.md](architecture.md#a-request-end-to-end). Component ids change when a component is drawn again; take
  them from the latest response.
