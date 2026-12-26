<?php
/*
 * Checks the component features that need no backend: $this->name finding a component before the AM, setRendered,
 * TabStrip tabs that are not rendered, disabled or not closeable, handlers ignoring an action on what is hidden,
 * read-only or not drawn, Group headings, TipGroup's tooltip markup, Date values and Template strings escaped unless noEscape(), setters without
 * E keeping their argument as a value, FileArea's markup and after-upload handler, escaping in ChoiceLov and the
 * SearchLov popup, Label and Button text escaping (and noEscape), Checkbox on and off values (by column type and
 * setOnOff), escaped attribute values, a Template's <skylin_channel> binding, finalInit running after the screen file, and the setters that return the component for chaining. Java objects are stand-ins, so no dev stack is needed.
 *
 *   php php/tests/components.php
 *
 * Exit code 0 when everything passed.
 */
error_reporting(E_ERROR | E_PARSE);
$failures = 0;
function check($name, $ok)
{
	global $failures;
	echo ($ok ? 'PASS  ' : 'FAIL  ').$name."\n";
	if (!$ok) $failures++;
}

function java_is_null($value)
{
	return $value === null;
}

require __DIR__.'/../skylin/Expression.php';
require __DIR__.'/../skylin/Application.php';
require __DIR__.'/../skylin/TabStrip.php';
require __DIR__.'/../skylin/Splitter.php';
require __DIR__.'/../skylin/Table.php';
require __DIR__.'/../skylin/FileArea.php';
require __DIR__.'/../skylin/ChoiceLov.php';
require __DIR__.'/../skylin/SearchLov.php';
require __DIR__.'/../skylin/Template.php';
require_once __DIR__.'/../skylin/Label.php';
require_once __DIR__.'/../skylin/Button.php';
require_once __DIR__.'/../skylin/Image.php';
require_once __DIR__.'/../skylin/IFrame.php';
require_once __DIR__.'/../skylin/Progress.php';
require_once __DIR__.'/../skylin/File.php';
require_once __DIR__.'/../skylin/Date.php';
require_once __DIR__.'/../skylin/Checkbox.php';
require_once __DIR__.'/../skylin/Response.php';
require_once __DIR__.'/../skylin/ClassLoader.php';

/** Stands in for a Java AM: a property is a view of that name, and finalInit is recorded. */
class StubAM
{
	public $finalInits = 0;
	public $channels = array();
	function __get($name)
	{
		return 'view '.$name;
	}
	function _getJavaObjectId()
	{
		return 57;
	}
	/** channel($templateId) without a row, channel($applicationId, $templateId, $row) on one. */
	function channel(...$args)
	{
		$this->channels[] = $args;
		return 'channel-of-'.$args[count($args) == 1 ? 0 : 1];
	}
	function finalInit()
	{
		$this->finalInits++;
		$GLOBALS['order'][] = 'finalInit';
	}
}

class StubText extends Component
{
	private $text;
	function __construct($text)
	{
		parent::__construct();
		$this->text = $text;
	}
	function render()
	{
		return $this->text;
	}
}

class StubRow
{
	private $values;
	function __construct($values)
	{
		$this->values = $values;
	}
	function getValue($col)
	{
		return $this->values[$col];
	}
}

class StubView
{
	private $rows;
	function __construct($rows)
	{
		$this->rows = $rows;
	}
	function getRows()
	{
		return $this->rows;
	}
	function _getJavaObjectId()
	{
		return 12;
	}
	public $grants = array();
	public $revoked = array();
	function allowFileUpload($owner, $nameColumn, $blobColumn)
	{
		$this->grants[] = array($owner, $nameColumn, $blobColumn);
		return 'token'.count($this->grants).'<"&>';
	}
	function revokeFileUpload($owner)
	{
		$this->revoked[] = $owner;
	}
}

/** A second Java object, with its own id. */
class OtherStubView extends StubView
{
	function _getJavaObjectId()
	{
		return 13;
	}
}

function setPrivate($object, $class, $property, $value)
{
	$p = new ReflectionProperty($class, $property);
	$p->setValue($object, $value);
}

function getPrivate($object, $class, $property)
{
	$p = new ReflectionProperty($class, $property);
	return $p->getValue($object);
}

/** An application as InitRequest would hold it, without the session setup of the constructor. */
function newApplication($am)
{
	$app = (new ReflectionClass('Application'))->newInstanceWithoutConstructor();
	setPrivate($app, 'Application', 'applicationId', 1);
	setPrivate($app, 'Application', 'applicationModules', array('am' => $am));
	setPrivate($app, 'Application', 'firstAm', $am);
	$app->setContextParam('application', $app);
	return $app;
}

$_SESSION['DEFAULT_ROW'] = new DefaultRow();
$am = new StubAM();
$app = newApplication($am);

// ---- $this->name: a component of the application first, then the first AM
$save = new StubText('save');
$app->setComponent('save', $save);
$other = new StubText('other');
$other->setContextParam('application', $app);
check('application: $this->id is the component', $app->save === $save);
check('component: $this->id is a component of its application', $other->save === $save);
check('application: a name that is no component is the AM\'s', $app->CustomerList === 'view CustomerList');
check('component: a name that is no component is the AM\'s', $other->CustomerList === 'view CustomerList');
$shadow = new StubText('shadow');
$app->setComponent('CustomerList', $shadow);
check('a component id hides a view of the same name', $other->CustomerList === $shadow);
check('the view stays reachable through getAM()', $other->getAM()->CustomerList === 'view CustomerList');

// ---- setRendered
$c = new StubText('c');
check('setRendered returns the component', $c->setRendered('false') === $c);
check('setRendered(\'false\') hides', !$c->getRendered());
check('setRendered(\'true\') shows', (bool)$c->setRendered('true')->getRendered());
check('setRendered(true) shows', (bool)$c->setRendered(true)->getRendered());
check('setRendered(false) hides', !$c->setRendered(false)->getRendered());

// ---- TabStrip: a tab that is not rendered is left out, and cannot be chosen
$tabs = new TabStrip();
$tabs->setTab('One', new StubText('content one'));
$tabs->setTab('Two', new StubText('content two'));
$tabs->setId('tabs');
$tabs->setContextParam('application', $app);
check('setTabRenderedE returns the strip', $tabs->setTabRenderedE('Two', 'return $this->c("showTwo");') === $tabs);
$tabs->setContextParam('showTwo', false);
$html = $tabs->render();
check('a hidden tab is not drawn', strpos($html, 'content one') !== false && strpos($html, 'content two') === false && strpos($html, 'Two') === false);
$tabs->setContextParam('showTwo', true);
$html = $tabs->render();
check('the tab is drawn once its expression is true', strpos($html, 'content one') !== false && strpos($html, 'content two') !== false);
$tabs->setContextParam('showTwo', false);
$tabs->changeTab('0');
$tabs->changeTab('1');
check('changeTab ignores a hidden tab', getPrivate($tabs, 'TabStrip', 'currentTab')->getHeading() === 'One');
$tabs->changeTab('9');
check('changeTab ignores a tab that does not exist', getPrivate($tabs, 'TabStrip', 'currentTab')->getHeading() === 'One');
$tabs->setContextParam('showTwo', true);
$tabs->changeTab('1');
check('changeTab goes to a shown tab', getPrivate($tabs, 'TabStrip', 'currentTab')->getHeading() === 'Two');
$tabs->changeTab('0');
$tabs->setTabEditableE('Two', 'return false;');
$tabs->changeTab('1');
check('changeTab ignores a disabled tab', getPrivate($tabs, 'TabStrip', 'currentTab')->getHeading() === 'One');
$tabs->setTabEditableE('Two', 'return true;');
$tabs->setRendered('false');
$tabs->changeTab('1');
check('changeTab does nothing while the strip is not rendered', getPrivate($tabs, 'TabStrip', 'currentTab')->getHeading() === 'One');
$tabs->setRendered('true');

// ---- TabStrip: only a tab drawn with a close button closes
$closing = new TabStrip();
$closing->setTab('A', new StubText('a'));
$closing->setTab('B', new StubText('b'));
$closing->setTab('C', new StubText('c'));
$closing->setId('closing');
$closing->setContextParam('application', $app);
$closing->getTabBySeq(0)->setCloseable(false);
$closing->closeTab('0');
check('closeTab ignores a tab that is not closeable', $closing->getTabBySeq(0) !== null);
$closing->setTabRenderedE('B', 'return false;');
$closing->closeTab('1');
check('closeTab ignores a hidden tab', $closing->getTabBySeq(1) !== null);
$closing->closeTab('9');
check('closeTab ignores a tab that does not exist', $closing->getTabIndex('C') == 2);
$closing->setRendered('false');
$closing->closeTab('2');
check('closeTab does nothing while the strip is not rendered', $closing->getTabBySeq(2) !== null);
$closing->setRendered('true');
$closing->setTabEditableE('C', 'return false;');
$closing->closeTab('2');
check('closeTab closes a disabled tab, which keeps its close button', $closing->getTabBySeq(2) === null && $closing->getTabIndex('C') == -1);

// ---- FileArea
$area = new FileArea('file', 'fileName');
$area->setId('area');
$area->setContextParam('application', $app);
$areaView = new StubView(array(new StubRow(array('fileName' => '<b>a&b.txt</b>')), new StubRow(array('fileName' => 'c.txt'))));
$area->setView($areaView);
$html = $area->render();
check('standalone: lists the file names, escaped', strpos($html, '&lt;b&gt;a&amp;b.txt&lt;/b&gt;') !== false && strpos($html, '<b>') === false && strpos($html, '>c.txt<') !== false);
check('standalone: class and view id', strpos($html, 'class="sky-file_area sky-file_area_standalone"') !== false && strpos($html, 'viewid="12"') !== false
	&& strpos($html, 'id="x1xareax0"') !== false);
check('rendering asks the view for an upload grant on its two columns, owned by the area', $areaView->grants === array(array('x1xareax0', 'fileName', 'file')));
check('the upload token is in the page, escaped', strpos($html, 'uploadtoken="token1&lt;&quot;&amp;&gt;"') !== false);
check('the column names are not in the page', strpos($html, 'namecol') === false && strpos($html, 'blobcol') === false);
$html = $area->render();
check('every render asks for a new grant and puts the new token in the page', count($areaView->grants) == 2 && strpos($html, 'uploadtoken="token2') !== false);
check('rendering the same view again revokes nothing (the new grant replaces the old)', $areaView->revoked === array());
$otherView = new OtherStubView(array());
$area->setView($otherView);
$area->render();
check('drawing another view revokes the grant on the previous one', $areaView->revoked === array('x1xareax0') && count($otherView->grants) == 1);
$area->setView(null);
$html = $area->render();
check('drawing no view revokes the grant too', $otherView->revoked === array('x1xareax0') && strpos($html, 'uploadtoken=""') !== false);
$area->setView($areaView);
$noView = new FileArea('file', 'fileName');
$noView->setId('noView');
$noView->setContextParam('application', $app);
$html = $noView->render();
check('no view: viewid and token are empty', strpos($html, 'viewid=""') !== false && strpos($html, 'uploadtoken=""') !== false);
$withChild = new FileArea('file', 'fileName');
$withChild->setId('withChild');
$withChild->setContextParam('application', $app);
$withChild->setView(new StubView(array(new StubRow(array('fileName' => 'a.txt')))));
check('setChild returns the child', $withChild->setChild(new StubText('the table')) instanceof StubText);
$html = $withChild->render();
check('with a child: draws the child, not the names', strpos($html, 'the table') !== false && strpos($html, 'a.txt') === false && strpos($html, 'sky-file_area_standalone') === false);
$withViewE = new FileArea('file', 'fileName');
$withViewE->setId('withViewE');
$withViewE->setContextParam('application', $app);
$withViewE->setViewE('return new StubView(array(new StubRow(array("fileName" => "from viewE"))));');
check('setViewE gives the view', strpos($withViewE->render(), 'from viewE') !== false);
$GLOBALS['uploaded'] = null;
check('afterUploadE returns the area', $area->afterUploadE('$GLOBALS["uploaded"] = $this->getId();') === $area);
$area->upload('0');
check('upload runs afterUploadE', $GLOBALS['uploaded'] === 'area');

// ---- not editable or not rendered: no token in the page, and the area's grant is withdrawn
$gated = new FileArea('file', 'fileName');
$gated->setId('gated');
$gatedView = new StubView(array());
$gated->setView($gatedView);
$context = array('application' => $app, 'canUpload' => true);
check('setEditableE returns the area', $gated->setEditableE('return $this->c("canUpload");') === $gated);
$gated->renderInContext($context);
check('editable: a grant', count($gatedView->grants) == 1 && $gatedView->revoked === array());
$context['canUpload'] = false;
$html = $gated->renderInContext($context);
check('a render while not editable revokes the grant', $gatedView->revoked === array('x1xgatedx0'));
check('and asks for no new one', count($gatedView->grants) == 1);
check('and puts no token in the page, marked disabled', strpos($html, 'uploadtoken=""') !== false && strpos($html, 'sky-file_area_disabled') !== false && strpos($html, 'viewid="12"') !== false);
$gated->renderInContext($context);
check('a second render while not editable has nothing left to revoke', $gatedView->revoked === array('x1xgatedx0'));
$context['canUpload'] = true;
$html = $gated->renderInContext($context);
check('editable again: a new grant and token', count($gatedView->grants) == 2 && strpos($html, 'uploadtoken="token2') !== false && strpos($html, 'sky-file_area_disabled') === false);
$gated->setRendered('false');
$html = $gated->renderInContext($context);
check('a render while not rendered revokes the grant', $gatedView->revoked === array('x1xgatedx0', 'x1xgatedx0') && count($gatedView->grants) == 2);
check('and draws only the hidden placeholder', strpos($html, 'display:none') !== false && strpos($html, 'uploadtoken') === false);
$gated->renderInContext($context);
check('a second render while not rendered has nothing left to revoke', count($gatedView->revoked) == 2);
$gated->setRendered('true');
$gated->renderInContext($context);
check('rendered again: a new grant', count($gatedView->grants) == 3);
check('setEditable returns the area', $gated->setEditable('false') === $gated);
$html = $gated->renderInContext($context);
check('setEditable(\'false\') revokes and gives no token', count($gatedView->revoked) == 3 && strpos($html, 'uploadtoken=""') !== false);

$gated->afterUploadE('$GLOBALS["uploaded"] = $this->getId();');
$GLOBALS['uploaded'] = null;
$gated->upload('0');
check('afterUploadE does not run while not editable', $GLOBALS['uploaded'] === null);
$gated->setEditable('true')->setRendered('false');
$gated->upload('0');
check('afterUploadE does not run while not rendered', $GLOBALS['uploaded'] === null);
$gated->setRendered('true');
$gated->upload('0');
check('afterUploadE runs while editable and rendered', $GLOBALS['uploaded'] === 'gated');

// ---- lists: labels, values and attributes are escaped
/** A display or filter column of a list. */
class StubLovColumn
{
	private $col, $label;
	function __construct($col, $label) { $this->col = $col; $this->label = $label; }
	function getDisplayColumn() { return $this->col; }
	function getDisplayLabel() { return $this->label; }
	function getDisplayWidth() { return '150px'; }
	function getFilterColumn() { return $this->col; }
	function getFilterLabel() { return $this->label; }
}

/** A list row: values by column and a link id. */
class StubLovRow extends StubRow
{
	private $linkId;
	function __construct($values, $linkId) { parent::__construct($values); $this->linkId = $linkId; }
	function getLinkId() { return $this->linkId; }
}

/** A list view with one display column, the city, and filters on it and on a number column. The labels hold markup. */
class StubLov
{
	private $rows;
	public $asked = array();
	function __construct($rows) { $this->rows = $rows; }
	function getRowByLinkId($id) { $this->asked[] = $id; return $this->rows[$id] ?? null; }
	function executeQueryOnOpen() { return false; }
	function getRows() { return $this->rows; }
	function getDisplayColumns() { return array(new StubLovColumn('city', '<i>City</i>')); }
	function getUserFilterColumns() { return array(new StubLovColumn('city', '<i>City</i>'), new StubLovColumn('cityId', 'ID')); }
	function getHtmlInputType($col) { return $col == 'cityId' ? 'number' : 'text'; }
	function getSeperator() { return ' '; }
	function getWidth() { return '300px'; }
}

/** The form row a list field sits on: its list view, its value and whether it is editable. */
class StubFormRow
{
	public $editable = true;
	public $error = null;
	private $lov, $value;
	function __construct($lov, $value) { $this->lov = $lov; $this->value = $value; }
	function getLinkedView($name) { return $this->lov; }
	function getValue($col) { return $this->value; }
	function getCurrentValueValidation($col) { return $this->error; }
	function isUpdateable($col) { return $this->editable; }
	function getLinkId() { return 0; }
	function getView() { return $this; }
	function getRowByLinkId($id) { return $this; }
}

$evil = '<script>alert(1)</script>&';
$evilEscaped = '&lt;script&gt;alert(1)&lt;/script&gt;&amp;';
$lovRows = array(new StubLovRow(array('city' => $evil), 0), new StubLovRow(array('city' => 'Cape Town'), 1));
$formRow = new StubFormRow(new StubLov($lovRows), $evil);

$choice = new ChoiceLov('city');
$choice->setId('choice');
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: option text is escaped', strpos($html, '>'.$evilEscaped.'</option>') !== false && strpos($html, '<script>') === false);
check('ChoiceLov: the matching option is still selected', strpos($html, 'selected>'.$evilEscaped.'</option>') !== false && strpos($html, '>Cape Town</option>') !== false);
$formRow->editable = false;
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: the read-only label is escaped', strpos($html, '>'.$evilEscaped.'</div>') !== false && strpos($html, '<script>') === false);
check('ChoiceLov: a read-only label has no tip', strpos($html, '_tip') === false);
$formRow->editable = true;

// ---- ChoiceLov: the drop-down sits in a tip, which shows a validation error while validate() is active
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: the drop-down is inside its tip', strpos($html, '<div id = "x1xchoicex0_tip" class = "sky-TextField_tip_disabled"><select id="x1xchoicex0"') === 0
	&& substr($html, -15) === '</select></div>');
$formRow->error = 'Choose a <city> & "go"';
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: no error is drawn while validate() is not active', strpos($html, 'error') === false);
$_REQUEST['SKYLIN_VALIDATE'] = true;
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: validate() draws the error frame with the error escaped as tip',
	strpos($html, '<div id = "x1xchoicex0_tip" class = "sky-TextField_tip sky-error" data-tip="Choose a &lt;city&gt; &amp; &quot;go&quot;"><select') === 0);
$formRow->error = null;
$html = $choice->renderInContext(array('application' => $app, 'row' => $formRow));
check('ChoiceLov: without an error the tip is plain again', strpos($html, 'class = "sky-TextField_tip_disabled"') !== false && strpos($html, 'data-tip') === false);
unset($_REQUEST['SKYLIN_VALIDATE']);

$search = new SearchLov('city');
$search->setId('search');
$search->setContextParam('application', $app);
$search->setContextParam('row', $formRow);
$html = $search->renderPopup();
check('SearchLov popup: row values are escaped', strpos($html, '>'.$evilEscaped.'</div>') !== false && strpos($html, '<script>') === false);
check('SearchLov popup: column and filter labels are escaped', substr_count($html, '&lt;i&gt;City&lt;/i&gt;') == 2 && strpos($html, '<i>') === false);
check('SearchLov popup: the other rows are drawn as they are', strpos($html, '>Cape Town</div>') !== false);
check('SearchLov popup: a filter has the input type of its column', strpos($html, 'sk_type="text" filter="city"') !== false
	&& strpos($html, 'sk_type="number" filter="cityId"') !== false);

// ---- Label and Button text are escaped unless noEscape(); attribute values are always escaped
$label = new Label($evil);
$label->setId('label');
$label->setContextParam('application', $app);
$html = $label->render();
check('Label: the text is escaped', strpos($html, '>'.$evilEscaped.'</div>') !== false && strpos($html, '<script>') === false);
$markupLabel = new Label('<b>bold</b>');
$markupLabel->setId('markupLabel');
$markupLabel->setContextParam('application', $app);
check('Label::noEscape returns the label', $markupLabel->noEscape() === $markupLabel);
check('Label: noEscape() writes the text as it is', strpos($markupLabel->render(), '><b>bold</b></div>') !== false);

$buttonRow = new StubLinkedRow(0);
$button = new Button();
$button->setId('button');
$button->setContextParam('application', $app);
$button->setContextParam('row', $buttonRow);
$GLOBALS['buttonText'] = $evil;
$button->setTextE('return $GLOBALS["buttonText"];');
$html = $button->render();
check('Button: the text is escaped', strpos($html, '>'.$evilEscaped.'</button>') !== false && strpos($html, '<script>') === false);
check('Button::noEscape returns the button', $button->noEscape() === $button);
$GLOBALS['buttonText'] = '<b>bold</b>';
check('Button: noEscape() writes the text as it is', strpos($button->render(), '><b>bold</b></button>') !== false);
$GLOBALS['attribute'] = 'x.png" onerror="alert(1)';
$attributeEscaped = 'x.png&quot; onerror=&quot;alert(1)';
$imageButton = new Button();
$imageButton->setId('imageButton');
$imageButton->setContextParam('application', $app);
$imageButton->setContextParam('row', $buttonRow);
setPrivate($imageButton, 'Button', 'imageE2', 'return $GLOBALS["attribute"];');
$html = $imageButton->render();
check('Button: the image source is escaped', strpos($html, 'src="'.$attributeEscaped.'"') !== false && strpos($html, '" onerror="') === false);

$image = new Image();
$image->setId('image');
$image->setContextParam('application', $app);
$image->setSourceE('return $GLOBALS["attribute"];');
$html = $image->noLoad()->render();
check('Image: the source is escaped', strpos($html, 'src="'.$attributeEscaped.'"') !== false && strpos($html, '" onerror="') === false);

$frame = new IFrame('return $GLOBALS["attribute"];');
$frame->setId('frame');
$frame->setContextParam('application', $app);
$frame->setOnloadE('return "loaded(\"a\")";');
$html = $frame->render();
check('IFrame: the source is escaped', strpos($html, 'src="'.$attributeEscaped.'"') !== false && strpos($html, '" onerror="') === false);
check('IFrame: onload is escaped', strpos($html, 'onload="loaded(&quot;a&quot;)"') !== false);

$progress = new Progress();
$progress->setId('progress');
$progress->setContextParam('application', $app);
$progress->setValueE('return $GLOBALS["attribute"];');
$progress->setMaxE('return "1\" x=\"y";');
$html = $progress->render();
check('Progress: value and max are escaped', strpos($html, 'value="'.$attributeEscaped.'"') !== false && strpos($html, 'max="1&quot; x=&quot;y"') !== false);

// ---- Template: <skylin_channel> asks the AM for the channel only when the template uses it
/** A row with a link id and an AM: a Java row, or a NullViewRow (null link id). */
class StubLinkedRow
{
	private $linkId;
	public $am;
	function __construct($linkId, $am = null) { $this->linkId = $linkId; $this->am = $am; }
	function getLinkId() { return $this->linkId; }
	function getAM() { return $this->am; }
}

function newTemplate($app, $html, $id = null)
{
	$t = new Template();
	setPrivate($t, 'Template', 'html', $html);
	if ($id !== null) $t->setId($id);
	$t->setContextParam('application', $app);
	return $t;
}

$plain = newTemplate($app, '<div id="<skylin_comId>"><skylin_amId></div>', 'plain');
check('Template: without <skylin_channel> the AM is not asked', $plain->render() === '<div id="x1xplainx0">57</div>' && $am->channels === array());

$chat = newTemplate($app, "registerChannel('<skylin_channel>',f);wsChannelMessage('<skylin_channel>',m);", 'chat');
check('Template: <skylin_channel> is the AM\'s channel, wherever it appears', $chat->render() === "registerChannel('channel-of-chat',f);wsChannelMessage('channel-of-chat',m);");
check('Template: asked once per render, with the id and no row', $am->channels === array(array('chat')));

$am->channels = array();
$rowAm = new StubAM();
$onRow = new StubLinkedRow('3x1x2', $rowAm);
$card = newTemplate($app, '<skylin_channel>', 'card');
$card->setContextParam('row', $onRow);
$card->render();
check('Template: on a row, the row\'s AM is asked, with the application id, the id and the row', $rowAm->channels === array(array(1, 'card', $onRow)) && $am->channels === array());

$card->setContextParam('row', new StubLinkedRow(null, $rowAm));
$card->render();
check('Template: a row without a link id (NullViewRow) counts as no row', $am->channels === array(array('card')));

$am->channels = array();
$numbered = newTemplate($app, '<skylin_channel>');
setPrivate($numbered, 'Component', 'id', 5);
$numbered->render();
check('Template: a numbered template passes its number as a string', $am->channels === array(array('5')));

// ---- Group heading, Date value and Template strings are escaped unless noEscape()
$heading = new Group();
$heading->setId('heading');
$heading->setContextParam('application', $app);
$heading->setText($evil);
check('Group: the heading is escaped', strpos($heading->render(), '>'.$evilEscaped.'</div>') !== false && strpos($heading->render(), '<script>') === false);
check('Group::noEscape returns the group', $heading->noEscape() === $heading);
$heading->setText('<b>bold</b>');
check('Group: noEscape() writes the heading as it is', strpos($heading->render(), '><b>bold</b></div>') !== false);

// ---- TipGroup: the children as a Group draws them, then the tooltip hidden in its own wrapper
/** Records the context it is drawn in. */
class ContextProbe extends Component
{
	public $seen;
	function render()
	{
		$this->seen = $this->getContext();
		return '<i>probe</i>';
	}
}
ClassLoader::load('TipGroup');
check('TipGroup: the class loader knows it', class_exists('TipGroup', false));
$tipGroup = new TipGroup();
$tipGroup->setId('tg');
$tipGroup->setContextParam('application', $app);
$tipRow = new class { function getLinkId() { return 'L7'; } };
$tipGroup->setContextParam('row', $tipRow);
$tipGroup->add(new StubText('<b>child</b>'));
$html = $tipGroup->render();
check('TipGroup: without a tooltip it draws as a Group with the TipGroup class',
	strpos($html, 'class="sky-group sky-TipGroup" id="'.$tipGroup->getFullId().'"') !== false && strpos($html, '<b>child</b>') !== false
	&& strpos($html, 'sky-TipGroup_tip') === false);
$probe = new ContextProbe();
$probe->setId('probe');
check('TipGroup::setTooltip returns the group', $tipGroup->setTooltip($probe) === $tipGroup && $tipGroup->getTooltip() === $probe);
$html = $tipGroup->render();
$wrapper = '<div class="sky-TipGroup_tip" id="'.$tipGroup->getFullId().'_tip"><i>probe</i></div>';
check('TipGroup: the tooltip follows the children in its wrapper, inside the group',
	strpos($html, '<b>child</b>'.$wrapper.'</div>') !== false);
check('TipGroup: the tooltip is drawn on the group\'s row, with the group as its parent',
	$probe->seen['row'] === $tipRow && $probe->seen['parent'] === $tipGroup);
$probe->setRendered('false');
check('TipGroup: a tooltip that is not rendered leaves its placeholder for refresh()',
	strpos($tipGroup->render(), '<div class="sky-TipGroup_tip" id="'.$tipGroup->getFullId().'_tip"><div id="'.$probe->getFullId().'" style="display:none"></div></div>') !== false);
$tipGroup->setTooltip(null)->addClass('wide');
check('TipGroup: setTooltip(null) removes the tooltip; added classes stay',
	strpos($tipGroup->render(), 'sky-TipGroup_tip') === false && strpos($tipGroup->render(), 'class="sky-group sky-TipGroup wide"') !== false);
try
{
	$tipGroup->noTag();
	check('TipGroup: noTag() is refused', false);
}
catch (LogicException $e)
{
	check('TipGroup: noTag() is refused', true);
}

// ---- TipGroup deferTooltip: the tooltip is rendered on the server when the pointer rests on the group
/** A row that its view finds again by link id 7 only. */
class TipStubRow
{
	function getView() { return $this; }
	function getRowByLinkId($id) { return $id === '7' ? $this : null; }
	function getLinkId() { return 7; }
}
$deferRow = new TipStubRow();
$deferProbe = new ContextProbe();
$deferProbe->setId('deferprobe');
$deferred = new TipGroup();
$deferred->setId('dg');
$deferred->setContextParam('application', $app);
$deferred->setContextParam('row', $deferRow);
check('TipGroup::deferTooltip returns the group', $deferred->setTooltip($deferProbe)->deferTooltip() === $deferred && $deferred->isDeferred());
$html = $deferred->render();
$tipId = $deferred->getFullId().'_tip';
check('TipGroup deferred: the box holds "Loading..." and an empty body, and the tooltip is not rendered',
	strpos($html, '<div class="sky-TipGroup_tip" id="'.$tipId.'" data-defer="once"><div class="sky-TipGroup_loading">Loading...</div><div class="sky-TipGroup_body" id="'.$tipId.'body"></div></div>') !== false
	&& $deferProbe->seen === null);
$GLOBALS['deferredRow'] = null;
check('TipGroup::setOnDeferredRenderE returns the group', $deferred->setOnDeferredRenderE('$GLOBALS["deferredRow"] = $this->r();') === $deferred);
$before = responses();
$deferred->deferredRender('7');
check('TipGroup deferredRender: runs the handler on the row, then renders the tooltip on it into the body',
	responses() == $before + 1 && $GLOBALS['deferredRow'] === $deferRow && $deferProbe->seen['row'] === $deferRow
	&& end($_SESSION['RESPONSE']) === 'setdiv,'.$tipId.'body-<div class="sky-TipGroup_body" id="'.$tipId.'body"><i>probe</i></div>');
$GLOBALS['deferredRow'] = null;
$deferred->deferredRender('8');
check('TipGroup deferredRender: a row that is gone gets an empty body, without the handler',
	end($_SESSION['RESPONSE']) === 'setdiv,x1xdgx8_tipbody-<div class="sky-TipGroup_body" id="x1xdgx8_tipbody"></div>' && $GLOBALS['deferredRow'] === null);
$deferred->deferredRender('7');
check('TipGroup deferredRender: the next hover finds its row again', $GLOBALS['deferredRow'] === $deferRow);
$GLOBALS['deferredRow'] = null;
$deferred->setRendered('false');
$deferred->deferredRender('7');
check('TipGroup deferredRender: a group that is not rendered gets an empty body, without the handler',
	end($_SESSION['RESPONSE']) === 'setdiv,'.$tipId.'body-<div class="sky-TipGroup_body" id="'.$tipId.'body"></div>' && $GLOBALS['deferredRow'] === null);
$deferred->setRendered('true');
check('TipGroup::alwaysReload defers and asks again on every hover',
	$deferred->alwaysReload() === $deferred && strpos($deferred->render(), 'data-defer="always"') !== false);
$offRowProbe = new ContextProbe();
$offRow = new TipGroup();
$offRow->setId('og');
$offRow->setContextParam('application', $app);
$offRow->setTooltip($offRowProbe)->deferTooltip();
$offRow->render();
$offRow->deferredRender('0');
check('TipGroup deferredRender: a group off the rows renders without a row lookup',
	end($_SESSION['RESPONSE']) === 'setdiv,x1xogx0_tipbody-<div class="sky-TipGroup_body" id="x1xogx0_tipbody"><i>probe</i></div>');
$plain = new TipGroup();
$plain->setId('pg');
$plain->setContextParam('application', $app);
$plainProbe = new ContextProbe();
$plain->setTooltip($plainProbe);
$plain->render();
$plainProbe->seen = null;
$plain->deferredRender('0');
check('TipGroup deferredRender: a tooltip that is not deferred is not rendered again',
	end($_SESSION['RESPONSE']) === 'setdiv,x1xpgx0_tipbody-<div class="sky-TipGroup_body" id="x1xpgx0_tipbody"></div>' && $plainProbe->seen === null);

$savedUtil = $_SESSION['UTIL'];
$_SESSION['UTIL'] = new class { function dateToString($v, $format) { return $v; } };
$date = new Date('city');
$date->setId('date');
$date->setTypeE('return "date";');
$dateRow = new StubFormRow(null, '01-Jan-2026" onfocus="alert(1)');
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date: the editable value is escaped', strpos($html, 'value = "01-Jan-2026&quot; onfocus=&quot;alert(1)"') !== false);
$dateRow = new StubFormRow(null, '<b>01-Jan-2026</b>');
$dateRow->editable = false;
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date: the read-only value is escaped', strpos($html, '>&lt;b&gt;01-Jan-2026&lt;/b&gt;</div>') !== false);
check('Date::noEscape returns the field', $date->noEscape() === $date);
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date: noEscape() writes the value as it is', strpos($html, '><b>01-Jan-2026</b></div>') !== false);
$_SESSION['UTIL'] = new class { function dateToString($v, $format) { return $format; } };
$dateRow = new StubFormRow(null, 'ts');
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date: without includeTime the value is dd-MMM-yyyy and the field has no sk_time',
	strpos($html, 'value = "dd-MMM-yyyy"') !== false && strpos($html, 'sk_time') === false);
check('Date::includeTime returns the field', $date->includeTime() === $date);
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date::includeTime(): hh:mm, and sk_time="0" for the calendar',
	strpos($html, 'value = "dd-MMM-yyyy HH:mm"') !== false && strpos($html, 'sk_time="0"') !== false);
$date->includeTime('1');
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date::includeTime(1): hh:mm:ss, and sk_time="1" for the calendar',
	strpos($html, 'value = "dd-MMM-yyyy HH:mm:ss"') !== false && strpos($html, 'sk_time="1"') !== false);
$dateRow->editable = false;
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date::includeTime(1): the read-only value has the time too', strpos($html, '>dd-MMM-yyyy HH:mm:ss</div>') !== false);
foreach (array(2, 3, -1, 'x', null) as $bad)
{
	$thrown = null;
	try { $date->includeTime($bad); } catch (Exception $e) { $thrown = $e->getMessage(); }
	check('Date::includeTime('.var_export($bad, true).') throws'.($bad === 2 ? ' (milliseconds are not implemented yet)' : ''),
		$thrown !== null && ($bad !== 2 || strpos($thrown, 'not implemented') !== false));
}
$html = $date->renderInContext(array('application' => $app, 'row' => $dateRow));
check('Date::includeTime: a refused precision keeps the one before', strpos($html, '>dd-MMM-yyyy HH:mm:ss</div>') !== false);
$_SESSION['UTIL'] = new class { function stringToDate($s) { return null; } };
$refused = new Date('city');
$refused->setId('refused');
$refused->setContextParam('application', $app);
$refused->setContextParam('row', new StubFormRow(null, null));
$_SESSION['RESPONSE'] = array();
check('Date::valueChange returns false for text that is not a date, so Enter does not run the action',
	$refused->valueChange('0', 'not a date') === false
	&& in_array('setattr,'.$refused->getFullId().'_tip,data-tip,Invalid Date Format', $_SESSION['RESPONSE']));
$_SESSION['UTIL'] = $savedUtil;

$strings = newTemplate($app, '<p title="<skylin_tip>"><skylin_text></p><script>var n = <skylin_json>;</script>', 'strings');
$strings->setString('tip', '" onmouseover="alert(1)');
$strings->setStringE('text', function () { return $GLOBALS['evil']; });
$strings->setStringE('json', 'return json_encode("a\"b");');
$GLOBALS['evil'] = $evil;
$html = $strings->render();
check('Template: setString is escaped', strpos($html, 'title="&quot; onmouseover=&quot;alert(1)"') !== false);
check('Template: setStringE is escaped', strpos($html, '<p title="&quot; onmouseover=&quot;alert(1)">'.$evilEscaped.'</p>') === 0);
check('Template::noEscape returns the template', $strings->noEscape('json') === $strings);
$html = $strings->render();
check('Template: noEscape(name) writes that binding as it is', strpos($html, 'var n = "a\"b";') !== false);
check('Template: and still escapes the others', strpos($html, $evilEscaped) !== false && strpos($html, '<script>alert') === false);
$strings->noEscape();
check('Template: noEscape() writes every binding as it is', strpos($strings->render(), '<p title="" onmouseover="alert(1)">'.$evil.'</p>') === 0);
check('Template: built-in bindings still work', newTemplate($app, '<i id="<skylin_comId>"><skylin_amId></i>', 'builtIn')->render() === '<i id="x1xbuiltInx0">57</i>');

// ---- setters that take a value keep it as a value: it is never run as code
$GLOBALS['ran'] = false;
$code = '"; $GLOBALS["ran"] = true; return "';
$valueButton = new Button();
$valueButton->setId('valueButton');
$valueButton->setContextParam('application', $app);
$valueButton->setContextParam('row', $buttonRow);
$valueButton->setText($code)->setTitle($code);
$html = $valueButton->render();
check('Button::setText and setTitle: text that looks like code is shown as text', $GLOBALS['ran'] === false
	&& $valueButton->getText() === $code && $valueButton->getTitle() === $code && strpos($html, Component::escapeHtml($code)) !== false);
$valueButton->setText('Cost: $5 \\ "net"');
check('Button::setText keeps $, \\ and quotes', $valueButton->getText() === 'Cost: $5 \\ "net"');
$valueButton->setText('')->setImage($code);
check('Button::setImage keeps the path as it is', $valueButton->getImage() === $code && $GLOBALS['ran'] === false);
$appWithDir = newApplication($am);
setPrivate($appWithDir, 'Application', 'dir', 'applications/demo');
$valueButton->setContextParam('application', $appWithDir);
$valueButton->setImageRel('icons/a".png');
check('Button::setImageRel puts the screen directory in front', $valueButton->getImage() === 'applications/demo/icons/a".png');
$relImage = new Image();
$relImage->setContextParam('application', $appWithDir);
$relImage->setSourceRel('pics/'.$code);
check('Image::setSourceRel keeps the path as it is', $relImage->getSource() === 'applications/demo/pics/'.$code && $GLOBALS['ran'] === false);
$styled = new SearchLov('city');
$styled->setContextParam('application', $app);
$styled->setContextParam('row', $formRow);
$styled->setTextStyle('width:36px;'.$code);
check('SearchLov::setTextStyle keeps the style as it is', $styled->getStyle() === 'width:36px;'.$code && $GLOBALS['ran'] === false);
$styled->setInListValidation(false);
check('SearchLov::setInListValidation works', getPrivate($styled, 'SearchLov', 'doInListValidationE') === 'return false;');
$address = new IFrame();
$address->setId('address');
$address->setContextParam('application', $app);
check('IFrame::setUrl returns the frame', $address->setUrl('https://example.test/?a=1&b='.$code) === $address);
check('IFrame::setUrl keeps the address as a value, escaped in the page', strpos($address->render(), 'src="https://example.test/?a=1&amp;b='.Component::escapeHtml($code).'"') !== false
	&& $GLOBALS['ran'] === false);
$address->setUrlE(function () { return 'https://example.test/e'; });
check('IFrame::setUrlE takes an expression', strpos($address->render(), 'src="https://example.test/e"') !== false);

/** True when $make throws InvalidArgumentException. */
function refusesValue($make)
{
	try
	{
		$make();
	}
	catch (InvalidArgumentException $e)
	{
		return true;
	}
	return false;
}
$flagged = new TextField('city');
check('setRendered and setEditable take true and false', !$flagged->setRendered('false')->getRendered() && (bool)$flagged->setRendered(true)->getRendered()
	&& !$flagged->setEditable(false)->getEditable() && (bool)$flagged->setEditable('true')->getEditable());
check('setRendered refuses code', refusesValue(function () { $GLOBALS['flagged']->setRendered('$GLOBALS["ran"] = true'); }) && $GLOBALS['ran'] === false);
check('setEditable refuses code', refusesValue(function () { $GLOBALS['flagged']->setEditable('!$this->c("locked")'); }));
check('setMinDec takes a whole number and refuses code', $flagged->setMinDec(2)->getMinDecE() === 2
	&& refusesValue(function () { $GLOBALS['flagged']->setMinDec('2; $GLOBALS["ran"] = true'); }) && $GLOBALS['ran'] === false);
check('Splitter::setClosed takes true and false', (bool)(new Splitter())->setClosed('true')->getClosed() && !(new Splitter())->setClosed(false)->getClosed());
check('Table::setEnableUserRowSelection takes true and false', !(new Table())->setEnableUserRowSelection('false')->getEnableUserRowSelection());

// ---- finalInit runs once for every AM, after the screen file
$root = sys_get_temp_dir().DIRECTORY_SEPARATOR.'skylin-components-'.getmypid();
mkdir("$root/applications", 0777, true);
file_put_contents("$root/applications/screen.php", '<?php $GLOBALS["order"][] = "screen"; $this->applicationModules["second"] = $GLOBALS["secondAm"];');
$_SERVER['DOCUMENT_ROOT'] = $root;
$_SESSION['UTIL'] = new class { function getFrameworkParam($name) { return ''; } };
$GLOBALS['order'] = array();
$GLOBALS['secondAm'] = new StubAM();
$screen = (new ReflectionClass('Application'))->newInstanceWithoutConstructor();
setPrivate($screen, 'Application', 'applicationModules', array());
setPrivate($screen, 'Application', 'name', 'screen');
$screen->create();
check('finalInit runs after the screen file', $GLOBALS['order'] === array('screen', 'finalInit'));
check('finalInit runs once per AM', $GLOBALS['secondAm']->finalInits === 1);
unlink("$root/applications/screen.php");
rmdir("$root/applications");
rmdir($root);

// ---- handlers: an action posted for what the user cannot use (hidden, read-only, not drawn) does nothing
/** The row a handler finds for the posted link id: itself. Values by column, and the files set on it. */
class StubClickRow
{
	public $editable = true;
	public $files = array();
	private $values;
	function __construct($values = array()) { $this->values = $values; }
	function getView() { return $this; }
	function getRowByLinkId($id) { return $this; }
	function getLinkId() { return 0; }
	function isUpdateable($col) { return $this->editable; }
	function getValue($col) { return $this->values[$col]; }
	function setFileFromFrontEnd($col, $location, $nameCol, $name) { $this->files[] = $name; return null; }
}

/** A file column's value: its size and download address. */
class StubBlob
{
	private $size;
	function __construct($size) { $this->size = $size; }
	function size() { return $this->size; }
	function getUrl($name) { return 'url-of-'.$name; }
}

function onRow($component, $id, $row)
{
	global $app;
	$component->setId($id);
	$component->setContextParam('application', $app);
	$component->setContextParam('row', $row);
	return $component;
}

function responses()
{
	return count($_SESSION['RESPONSE'] ?? array());
}

$clickRow = new StubClickRow(array('doc' => new StubBlob(3), 'docName' => 'a.pdf'));
$GLOBALS['clicks'] = 0;

$field = onRow((new TextField('doc'))->setActionE('$GLOBALS["clicks"]++;'), 'field', $clickRow);
$field->click('0');
check('TextField click: runs the action on an editable field', $GLOBALS['clicks'] == 1);
$clickRow->editable = false;
$field->click('0');
check('TextField click: not on a read-only field', $GLOBALS['clicks'] == 1);
$clickRow->editable = true;
$field->setRendered('false');
$field->click('0');
check('TextField click: not on a hidden field', $GLOBALS['clicks'] == 1);

$clickImage = onRow((new Image())->onClickE('$GLOBALS["clicks"]++;'), 'clickImage', $clickRow);
$clickImage->click('0');
check('Image click: runs onClick', $GLOBALS['clicks'] == 2);
$clickImage->setRendered('false');
$clickImage->click('0');
check('Image click: not on a hidden image', $GLOBALS['clicks'] == 2);

$group = onRow(new Group(), 'group', $clickRow);
$group->click('0');
check('Group click: nothing on a group that is not clickable', $GLOBALS['clicks'] == 2);
$group->onClickE('$GLOBALS["clicks"]++;');
$group->click('0');
check('Group click: runs onClick', $GLOBALS['clicks'] == 3);
$group->setRendered('false');
$group->click('0');
check('Group click: not on a hidden group', $GLOBALS['clicks'] == 3);

$events = onRow(newTemplate($app, ''), 'events', $clickRow);
$events->setEventE('go', '$GLOBALS["clicks"]++; $GLOBALS["eventData"] = $this->c("eventData");');
$events->event('0', 'go', 'data');
check('Template event: runs the event with its data', $GLOBALS['clicks'] == 4 && $GLOBALS['eventData'] === 'data');
$events->event('0', 'other', 'data');
check('Template event: nothing for an event it does not have', $GLOBALS['clicks'] == 4);
$events->setRendered('false');
$events->event('0', 'go', 'data');
check('Template event: not on a hidden template', $GLOBALS['clicks'] == 4);

/** A File that counts its refreshes instead of drawing itself. */
class TestFile extends File
{
	public $refreshed = 0;
	function refreshInRow($row) { $this->refreshed++; }
}
$_FILES['FILE_UPLOAD_FILE'] = array('tmp_name' => 'upload.tmp', 'name' => 'b.pdf');
$file = onRow(new TestFile('doc', 'docName'), 'file', $clickRow);
$file->fileChange('0', null, null);
check('File upload: sets the file on an editable field', $clickRow->files === array('b.pdf') && $file->refreshed == 1);
$clickRow->editable = false;
$file->fileChange('0', null, null);
check('File upload: not on a read-only field', count($clickRow->files) == 1);
$clickRow->editable = true;
$file->setUploadRendered('false');
$file->fileChange('0', null, null);
check('File upload: not without an upload button', count($clickRow->files) == 1);
$file->setUploadRendered('true')->setRendered('false');
$file->fileChange('0', null, null);
check('File upload: not on a hidden field', count($clickRow->files) == 1 && $file->refreshed == 1);
$file->setRendered('true');
$before = responses();
$file->download('0');
check('File download: sends the address', responses() == $before + 1 && end($_SESSION['RESPONSE']) === 'setattr,x1xfilex0,urltodownload,url-of-a.pdf');
$clickRow->editable = false;
$file->download('0');
check('File download: also on a read-only field', responses() == $before + 2);
$clickRow->editable = true;
$file->setDownloadRendered('false');
$file->download('0');
check('File download: not without a download button', responses() == $before + 2);
$file->setDownloadRendered('true')->setRendered('false');
$file->download('0');
check('File download: not on a hidden field', responses() == $before + 2);

$popup = onRow(new SearchLov('city'), 'popup', $formRow);
$before = responses();
$popup->searchLovClick('0');
check('SearchLov: the button opens the popup', responses() == $before + 2);
$formRow->editable = false;
$popup->searchLovClick('0');
check('SearchLov: not on a read-only field', responses() == $before + 2);
$formRow->editable = true;
$popup->setRendered('false');
$popup->searchLovClick('0');
check('SearchLov: not on a hidden field', responses() == $before + 2);

$cities = $formRow->getLinkedView('city_lov');
$pick = onRow(new ChoiceLov('city'), 'pick', $formRow);
$formRow->editable = false;
$pick->selectRow('0', '1');
check('Lov selectRow: not on a read-only field', $cities->asked === array());
$formRow->editable = true;
$pick->setRendered('false');
$pick->selectRow('0', '1');
check('Lov selectRow: not on a hidden field', $cities->asked === array());
$pick->setRendered('true');
$pick->selectRow('0', '7');
check('Lov selectRow: a list row that does not exist is ignored', $cities->asked === array('7'));

/** A table row that records what is done to it. */
class StubTableRow
{
	public $done = array();
	public $draggable = true;
	function moveTo($row) { $this->done[] = 'moved'; }
	function moveToPage($page, $size) { $this->done[] = 'page '.$page; }
	function toggleTreeExpanded() { $this->done[] = 'toggled'; }
	function isSelectable() { return true; }
}

/** A table's view: rows by link id, the columns it sorts on, and the sorts and column moves asked of it. */
class StubTableView
{
	public $rows;
	public $sorts = array();
	public $colMoves = array();
	function __construct($rows) { $this->rows = $rows; }
	function getRowByLinkId($id) { return $this->rows[$id] ?? null; }
	function canSortOn($col) { return $col === 'city'; }
	function setSort($col, $dir) { $this->sorts[] = $col.' '.$dir; }
	function moveCol($from, $to) { $this->colMoves[] = $from.' '.$to; }
}

/** A Table that counts its refreshes instead of drawing itself. */
class TestTable extends Table
{
	public $refreshed = 0;
	function refresh() { $this->refreshed++; }
}

function newGrid($view)
{
	global $app;
	$grid = new TestTable();
	setPrivate($grid, 'Table', 'view', $view);
	$grid->setId('grid');
	$grid->setContextParam('application', $app);
	return $grid;
}

$gridView = new StubTableView(array(new StubTableRow(), new StubTableRow()));
$grid = newGrid($gridView);
$first = $gridView->rows[0];
$grid->dragRow('0', '1');
$grid->dragRowToPage('0', 1);
check('Table: rows do not move without setRowDraggableE', $first->done === array());
$grid->setRowDraggableE('return $row->draggable;');
$grid->dragRow('0', '1');
check('Table: a draggable row moves onto another', $first->done === array('moved') && $grid->refreshed == 1);
$grid->dragRowToPage('0', 2);
check('Table: a draggable row moves to a page', $first->done === array('moved', 'page 2'));
$grid->dragRowToPage('0', -1);
$grid->dragRow('0', '9');
$grid->dragRow('9', '1');
$grid->dragRowToPage('9', 1);
check('Table: no move to a negative page, onto a missing row or of a missing row', $first->done === array('moved', 'page 2') && $grid->refreshed == 2);
$first->draggable = false;
$grid->dragRow('0', '1');
check('Table: the expression sees the dragged row', count($first->done) == 2);
$first->draggable = true;
$grid->setRendered('false');
$grid->dragRow('0', '1');
$grid->dragRowToPage('0', 1);
$grid->toggleRow('0');
check('Table: no drag or toggle in a hidden table', count($first->done) == 2);
$grid->setRendered('true');
$grid->toggleRow('9');
$grid->toggleRow('0');
check('Table: toggleRow ignores a missing row and toggles a present one', end($first->done) === 'toggled' && count($first->done) == 3);

/** A column, as GridHeading asks it for the column it sorts on. */
class StubGridColumn
{
	private $sortCol;
	function __construct($sortCol) { $this->sortCol = $sortCol; }
	function getSortCol() { return $this->sortCol; }
}

function newHeading($grid, $sortCol, $key)
{
	$heading = new GridHeading(new StubGridColumn($sortCol));
	$heading->setKey($key);
	$heading->setContextParam('SKYLIN_TABLE', $grid);
	return $heading;
}

$cityHeading = newHeading($grid, 'city', 'city');
$nameHeading = newHeading($grid, 'name', 'name');
$cityHeading->sort('desc');
check('GridHeading sort: sorts on a sortable column', $gridView->sorts === array('city desc'));
$cityHeading->sort('sideways');
check('GridHeading sort: only asc, desc or nosort', count($gridView->sorts) == 1);
newHeading($grid, null, 'plain')->sort('asc');
$nameHeading->sort('asc');
check('GridHeading sort: not on a column without a sort column, or one the view does not sort on', count($gridView->sorts) == 1);
$cityHeading->dragCol($nameHeading);
check('GridHeading dragCol: not on a heading that is not draggable', $gridView->colMoves === array());
$cityHeading->makeDraggable();
$cityHeading->dragCol($nameHeading);
check('GridHeading dragCol: a draggable heading moves', $gridView->colMoves === array('city name'));
$cityHeading->dragCol(new StubText('not a heading'));
$cityHeading->dragCol(newHeading(newGrid(new StubTableView(array())), 'name', 'name'));
check('GridHeading dragCol: not onto something that is not a heading of the same table', count($gridView->colMoves) == 1);
$grid->setRendered('false');
$cityHeading->sort('asc');
$cityHeading->dragCol($nameHeading);
check('GridHeading: no sort or column move in a hidden table', count($gridView->sorts) == 1 && count($gridView->colMoves) == 1);
$grid->setRendered('true');

// ---- Checkbox: the on and off values follow the column type unless setOnOff sets them
/** A row with one column: the checkbox values Java gives for its type, its value and the values written to it. */
class StubCheckRow
{
	public $written = array();
	private $onOff, $value;
	function __construct($onOff, $value) { $this->onOff = $onOff; $this->value = $value; }
	function getCheckboxValues($col) { return $this->onOff; }
	function getValue($col) { return $this->value; }
	function setValueFromFrontEnd($col, $value) { $this->written[] = $value; $this->value = $value; return null; }
	function isUpdateable($col) { return true; }
	function getCurrentValueValidation($col) { return null; }
	function getView() { return $this; }
	function getRowByLinkId($id) { return $this; }
	function getLinkId() { return 0; }
}

function isChecked($checkbox)
{
	return strpos($checkbox->render(), 'checked="true"') !== false;
}

$textRow = new StubCheckRow(array('Y', 'N'), 'Y');
$check = onRow(new Checkbox('flag'), 'check', $textRow);
check('Checkbox: a text column is checked on Y', isChecked($check));
$check->click('0');
check('Checkbox: a click on a checked text column writes N', $textRow->written === array('N') && !isChecked($check));
$check->click('0');
check('Checkbox: a click on an unchecked text column writes Y', $textRow->written === array('N', 'Y'));

$numberRow = new StubCheckRow(array(1, 0), 1.0);
$check = onRow(new Checkbox('flag'), 'check', $numberRow);
check('Checkbox: a number column is checked on 1, which reads as 1.0', isChecked($check));
$check->click('0');
$check->click('0');
check('Checkbox: a number column writes 0 and 1', $numberRow->written === array(0, 1));
$check = onRow(new Checkbox('flag'), 'check', new StubCheckRow(array(1, 0), 'Y'));
check('Checkbox: a number column is not checked on Y', !isChecked($check));

$booleanRow = new StubCheckRow(array(true, false), true);
$check = onRow(new Checkbox('flag'), 'check', $booleanRow);
check('Checkbox: a boolean column is checked on true', isChecked($check));
$check->click('0');
$check->click('0');
check('Checkbox: a boolean column writes false (not null) and true', $booleanRow->written === array(false, true));
$check = onRow(new Checkbox('flag'), 'check', new StubCheckRow(array(true, false), 'Y'));
check('Checkbox: a boolean column is not checked on Y', !isChecked($check));

$nullRow = new StubCheckRow(array(1, 0), null);
$check = onRow(new Checkbox('flag'), 'check', $nullRow);
$check->click('0');
check('Checkbox: an empty value is unchecked, and a click writes the on value', $nullRow->written === array(1));

$ownRow = new StubCheckRow(array('Y', 'N'), 'yes');
$check = onRow(new Checkbox('flag'), 'check', $ownRow);
check('Checkbox::setOnOff returns the checkbox', $check->setOnOff('yes', 'no') === $check);
check('Checkbox: setOnOff values decide whether it is checked', isChecked($check));
$check->click('0');
check('Checkbox: a click writes the setOnOff values', $ownRow->written === array('no'));

$check = onRow((new Checkbox())->setValueE('return "Y";'), 'check', new StubCheckRow(null, null));
check('Checkbox: one bound to no column uses Y and N', isChecked($check));
$check = onRow(new Checkbox('flag'), 'check', new StubCheckRow(null, 'Y'));
check('Checkbox: a row that gives no values (no row) uses Y and N', isChecked($check));

// ---- setters that return the component
$splitter = new Splitter();
check('Splitter::setClosed returns the splitter', $splitter->setClosed('true') === $splitter);
check('Splitter::setClosedE returns the splitter', $splitter->setClosedE('return false;') === $splitter);
$table = new Table();
check('Table::setHeight returns the table', $table->setHeight(300) === $table);

// ---- a frozen table keeps its classes
$frozen = new Table();
$frozen->setId('frozen');
$frozen->setContextParam('application', $app);
$frozen->addClass('dark-table');
check('Table: a table renders sky-table and its classes', strpos($frozen->render(), 'class="sky-table dark-table"') !== false);
$frozen->setFrozen(1);
check('Table: a frozen table renders sky-table_frozen and its classes', strpos($frozen->render(), 'class="sky-table_frozen dark-table"') !== false);

// ---- rows that scroll inside the table: setHeight and fillHeight
function newSizedTable($frozenCols)
{
	global $app;
	$table = new Table();
	$table->setId('sized');
	$table->setContextParam('application', $app);
	if ($frozenCols > 0)
	{
		$table->setFrozen($frozenCols);
	}
	return $table;
}
$html = newSizedTable(0)->render();
check('Table: without a height the rows do not scroll and there is no scrollbar of its own',
	strpos($html, 'data-scroll') === false && strpos($html, 'overflow-y') === false && strpos($html, 'sky-table_frozen_vscroll') === false);
$html = newSizedTable(0)->setHeight(300)->render();
check('Table: setHeight in pixels caps the rows, which scroll themselves', strpos($html, 'style="max-height:300px;overflow-x:hidden;overflow-y:auto"') !== false
	&& strpos($html, 'data-scroll="1"') !== false && strpos($html, 'data-fill') === false);
$html = newSizedTable(0)->setHeight('calc(100vh - 200px)')->render();
check('Table: setHeight takes a CSS height', strpos($html, 'max-height:calc(100vh - 200px);') !== false);
$html = newSizedTable(0)->setHeight('10px;background:url(x)')->render();
check('Table: setHeight cannot end the style declaration', strpos($html, 'max-height:10pxbackgroundurl(x);') !== false);
$html = newSizedTable(0)->setHeight(300)->setHeight(null)->render();
check('Table: setHeight(null) takes the height away', strpos($html, 'data-scroll') === false);
$html = newSizedTable(0)->fillHeight(200)->render();
check('Table: fillHeight leaves the height to the page script, with its minimum',
	strpos($html, 'data-scroll="1" data-fill="200"') !== false && strpos($html, 'style="overflow-x:hidden;overflow-y:auto"') !== false);
check('Table: fillHeight returns the table', ($sized = newSizedTable(0)) && $sized->fillHeight() === $sized && strpos($sized->render(), 'data-fill="150"') !== false);
$html = newSizedTable(1)->setHeight(300)->render();
check('Table: both halves of a frozen table follow one scrollbar right of the scrolling half',
	substr_count($html, 'style="max-height:300px;overflow-x:hidden;overflow-y:hidden"') == 2
	&& preg_match('/<div class="sky-table_frozen_row"[^>]*>.*<\/div><div class="sky-table_frozen_bar"><div class="sky-table_frozen_vscroll"><div><\/div><\/div><\/div><\/div><\/div>$/s', $html) === 1);
$html = newSizedTable(1)->render();
check('Table: a frozen table without a height has no scrollbar of its own', strpos($html, 'sky-table_frozen_bar') === false && strpos($html, 'overflow-y') === false);

echo $failures == 0 ? "\nAll passed\n" : "\n$failures FAILED\n";
exit($failures == 0 ? 0 : 1);
