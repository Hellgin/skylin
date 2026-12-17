
//prevents firefox from trying to "open" dragged elemented when they are dropped.
window.addEventListener("dragover",function(e){
	  e = e || event;
	  e.preventDefault();
	},false);
	window.addEventListener("drop",function(e){
	  e = e || event;
	  e.preventDefault();
	},false);

refreshListeners($(document));

/** Places #hover_info at the pointer of mouse event e. */
function positionHoverInfo(e)
{
	var adjustX = e.pageX + hoverInfoWidth - $(window).width();
	if (adjustX < 0)
	{
		adjustX = 0;
	}

	// below the pointer, or above it when it does not fit below (it would push the page down and add a scrollbar)
	var top = e.pageY + 5;
	var height = $('#hover_info').outerHeight();
	if (top + height > $(window).scrollTop() + $(window).height())
	{
		top = Math.max($(window).scrollTop(), e.pageY - 5 - height);
	}

    $('#hover_info').css({
       left:  e.pageX - adjustX,
       top:   top
    });
}
$(document).on('mousemove', positionHoverInfo);
$('#hover_info').hide();

/*
 * TipGroup tooltips (TipGroup::setTooltip). The tooltip is rendered hidden inside its TipGroup as #<group id>_tip.
 * On every pointer move the innermost TipGroup under the pointer that has a tooltip to show wins: its tooltip is shown
 * next to the pointer and the previous one hidden. Delegated to the document, so refreshed groups need nothing.
 *
 * A deferred tooltip (TipGroup::deferTooltip, data-defer "once" or "always") starts empty. When the pointer has rested
 * on the group for TIP_GROUP_DELAY ms, the box shows "Loading..." (data-state "loading") and TipGroup.php renders the
 * tooltip into #<group id>_tipbody (data-state "loaded"). "once" keeps it until the group is refreshed; "always" asks
 * again on the next hover.
 */
var TIP_GROUP_DELAY = 200;
var activeTipGroupTip = null;
var tipGroupTimer = null;
var tipGroupEvent = null;

/** Whether tip has something to show: a child that is not a hidden placeholder (a tooltip that is not rendered). */
function tipGroupHasContent(tip)
{
	var content = tip.hasAttribute('data-defer') ? document.getElementById(tip.id + 'body') : tip;
	return content != null && $(content).children().filter(function() { return this.style.display != 'none'; }).length > 0;
}

/** The tooltip element of the innermost TipGroup around el that has one to show (or to load), or null. */
function tipGroupTipAt(el)
{
	for (; el != null; el = el.parentElement)
	{
		if (el.classList != null && el.classList.contains('sky-TipGroup'))
		{
			var tip = document.getElementById(el.id + '_tip');
			// "always" asks again each hover, even when it had nothing; "once" until it has loaded
			if (tip != null && (tip.getAttribute('data-defer') == 'always'
				|| (tip.getAttribute('data-defer') == 'once' && tip.getAttribute('data-state') != 'loaded')
				|| tipGroupHasContent(tip)))
			{
				return tip;
			}
		}
	}
	return null;
}

/** Makes tip (or nothing, for null) the tooltip of the pointer: shown, or loaded first when it is deferred. */
function showTipGroupTip(tip)
{
	if (tip === activeTipGroupTip)
	{
		return;
	}
	if (activeTipGroupTip != null)
	{
		activeTipGroupTip.style.display = '';
	}
	clearTimeout(tipGroupTimer);
	tipGroupTimer = null;
	activeTipGroupTip = tip;
	if (tip == null)
	{
		return;
	}
	var defer = tip.getAttribute('data-defer');
	var state = tip.getAttribute('data-state');
	if (defer != null && state != 'loading' && (defer == 'always' || state != 'loaded'))
	{
		tipGroupTimer = setTimeout(function() { loadTipGroupTip(tip); }, TIP_GROUP_DELAY);
		return;
	}
	tip.style.display = 'block';
}

/** Asks TipGroup.php to render a deferred tooltip, showing "Loading..." meanwhile if the pointer is still on it. */
function loadTipGroupTip(tip)
{
	tipGroupTimer = null;
	tip.setAttribute('data-state', 'loading');
	if (tip === activeTipGroupTip)
	{
		tip.style.display = 'block';
		placeTipGroupTip(tip, tipGroupEvent);
	}
	$.post('skylin/TipGroup.php', {'tipGroup': tip.id.substring(0, tip.id.length - 4)}, function(data)
	{
		try
		{
			response(data);
			tip.setAttribute('data-state', 'loaded');
		}
		finally
		{
			tipGroupLoaded(tip);
		}
	}).fail(function() { tipGroupLoaded(tip); });
}

/** Shows a deferred tooltip whose answer came, or hides it when it has nothing; a failed one loads on the next hover. */
function tipGroupLoaded(tip)
{
	if (tip.getAttribute('data-state') != 'loaded')
	{
		tip.removeAttribute('data-state');
	}
	if (tip !== activeTipGroupTip)
	{
		return;
	}
	if (tip.getAttribute('data-state') == 'loaded' && tipGroupHasContent(tip))
	{
		placeTipGroupTip(tip, tipGroupEvent);
	}
	else
	{
		tip.style.display = '';
	}
}

/** Puts the tooltip below and right of the pointer, on the other side where it would leave the window. */
function placeTipGroupTip(tip, e)
{
	var x = e.clientX + 12;
	var y = e.clientY + 16;
	if (x + tip.offsetWidth > document.documentElement.clientWidth)
	{
		x = Math.max(0, e.clientX - 4 - tip.offsetWidth);
	}
	if (y + tip.offsetHeight > document.documentElement.clientHeight)
	{
		y = Math.max(0, e.clientY - 4 - tip.offsetHeight);
	}
	tip.style.left = x + 'px';
	tip.style.top = y + 'px';
}

$(document).on('mousemove', function(e)
{
	tipGroupEvent = e;
	var tip = tipGroupTipAt(e.target);
	showTipGroupTip(tip);
	if (tip != null)
	{
		if (tip.style.display == 'block')
		{
			placeTipGroupTip(tip, e);
		}
		// a cut-off read-only field inside the group shows its text in #hover_info; the group's tooltip replaces it
		var info = document.getElementById('hover_info');
		if (info != null && info.style.display != 'none')
		{
			$(info).html('').hide();
		}
	}
});
// the pointer left the window
$(document).on('mouseout', function(e)
{
	if (e.relatedTarget == null)
	{
		showTipGroupTip(null);
	}
});
// scrolling moves the group away under a pointer that stays still; the next move shows the tooltip again
document.addEventListener('scroll', function() { showTipGroupTip(null); }, true);

/*
 * Copying table rows. A Table is drawn with div elements, so the browser would copy every cell on a line of its own.
 * When the selection reaches over more than one cell of a shown Table, the copy holds the rows it touches instead, as
 * tab-separated text (a row per line) and as an HTML table, so a spreadsheet, a mail or a chat pastes rows and
 * columns. The heading and the footer come along when the selection touches them, and the two halves of a frozen row
 * are one row. A cell gives its shown text, the value of a text field, the chosen option of a list and Y or N for a
 * checkbox; never a password. A selection inside one cell or in a field copies as the browser does, and text outside
 * the tables is left out.
 */
var TABLE_COPY_ROOTS = '.sky-table, .sky-table_frozen';
var TABLE_COPY_CELLS = '.sky-col, .sky-heading-col, .sky-footer-col';
var TABLE_COPY_FIELD_TYPES = /^(text|search|email|tel|url|number|date|time|datetime-local|month|week)$/;

/** Whether el is seen: a closed ModalPanel keeps its box at opacity 0, and the box of a hidden tab is gone. */
function tableCopyShown(el)
{
	if (el.checkVisibility)
	{
		return el.checkVisibility({opacityProperty: true, visibilityProperty: true});
	}
	return el.getClientRects().length > 0;
}

/** The element at node (node itself, or the parent of a text node) or around it that matches selector, or null. */
function tableCopyClosest(node, selector)
{
	var el = node.nodeType == 1 ? node : node.parentElement;
	return el == null ? null : el.closest(selector);
}

/** Whether range takes in some of el: it ending right at the start of el, or starting right at its end, does not count. */
function tableCopyTouches(range, el)
{
	if (el == null || !range.intersectsNode(el))
	{
		return false;
	}
	var part = document.createRange();
	part.selectNodeContents(el);
	if (range.compareBoundaryPoints(Range.START_TO_START, part) > 0)
	{
		part.setStart(range.startContainer, range.startOffset);
	}
	if (range.compareBoundaryPoints(Range.END_TO_END, part) < 0)
	{
		part.setEnd(range.endContainer, range.endOffset);
	}
	return !part.collapsed;
}

/** Adds the shown text and field values under node to parts; a block element is set apart from its neighbours. */
function tableCopyText(node, parts)
{
	for (var child = node.firstChild; child != null; child = child.nextSibling)
	{
		if (child.nodeType == 3)
		{
			parts.push(child.nodeValue);
			continue;
		}
		if (child.nodeType != 1 || !tableCopyShown(child))
		{
			continue;
		}
		var block = !/^inline/.test(getComputedStyle(child).display);
		if (block)
		{
			parts.push(' ');
		}
		if (child.tagName == 'SELECT')
		{
			parts.push(child.selectedIndex < 0 ? '' : child.options[child.selectedIndex].text);
		}
		else if (child.tagName == 'TEXTAREA')
		{
			parts.push(child.value);
		}
		else if (child.tagName == 'INPUT')
		{
			if (child.type == 'checkbox' || child.type == 'radio')
			{
				parts.push(child.checked ? 'Y' : 'N');
			}
			else if (TABLE_COPY_FIELD_TYPES.test(child.type))
			{
				parts.push(child.value);
			}
		}
		else if (child.tagName == 'BR')
		{
			parts.push(' ');
		}
		else if (child.tagName != 'SCRIPT' && child.tagName != 'STYLE' && child.tagName != 'BUTTON')
		{
			tableCopyText(child, parts);
		}
		if (block)
		{
			parts.push(' ');
		}
	}
}

/** The texts of the cells of line, and of its right half in a frozen table (or null), on one line. */
function tableCopyCells(line, right)
{
	var cells = [];
	$(line).add(right).children(TABLE_COPY_CELLS).each(function()
	{
		var parts = [];
		tableCopyText(this, parts);
		cells.push(parts.join('').replace(/\s+/g, ' ').trim());
	});
	return cells;
}

/** The lines of table root that range touches, each {heading, cells}. */
function tableCopyLines(root, range)
{
	var frozen = $(root).hasClass('sky-table_frozen');
	var body = $(root).children('.sky-table_frozen_body');
	var left = frozen ? body.children('.sky-table_frozen_left').children('.sky-container') : $(root).children('.sky-container');
	var right = frozen ? body.children('.sky-table_frozen_row').children('.sky-container') : $();
	var lines = [];
	var add = function(line, rightLine, heading)
	{
		if (line != null && (tableCopyTouches(range, line) || tableCopyTouches(range, rightLine)))
		{
			lines.push({heading: heading, cells: tableCopyCells(line, rightLine)});
		}
	};
	add(left.children('.sky-heading')[0], right.children('.sky-heading')[0], true);
	left.children('.sky-table-col').children().each(function()
	{
		add(this, frozen ? document.getElementById(this.id + '_right') : null, false);
	});
	add(left.children('.sky-footer')[0], right.children('.sky-footer')[0], false);
	return lines;
}

/** The rows of the shown tables the selection reaches over, a list of lines per table, or null to let the browser copy. */
function tableCopySelection()
{
	var selection = window.getSelection();
	if (selection == null || selection.rangeCount == 0 || selection.isCollapsed)
	{
		return null;
	}
	var field = document.activeElement;
	if (field != null && (field.tagName == 'INPUT' || field.tagName == 'TEXTAREA'))
	{
		try
		{
			if (field.selectionStart != null && field.selectionStart != field.selectionEnd)
			{
				return null;
			}
		}
		catch (notText)
		{
		}
	}
	var range = selection.getRangeAt(0).cloneRange();
	var last = selection.getRangeAt(selection.rangeCount - 1);
	range.setEnd(last.endContainer, last.endOffset);
	var startCell = tableCopyClosest(range.startContainer, TABLE_COPY_CELLS);
	if (startCell != null && startCell === tableCopyClosest(range.endContainer, TABLE_COPY_CELLS))
	{
		return null;
	}
	// within one table (perhaps one inside a cell of another), or the outermost tables of a selection around them
	var inner = tableCopyClosest(range.commonAncestorContainer, TABLE_COPY_ROOTS);
	var roots = inner != null ? $(inner) : $(TABLE_COPY_ROOTS).filter(function()
	{
		return range.intersectsNode(this) && this.parentElement.closest(TABLE_COPY_ROOTS) == null;
	});
	var tables = [];
	roots.each(function()
	{
		if (!tableCopyShown(this))
		{
			return;
		}
		var lines = tableCopyLines(this, range);
		if (lines.length > 0)
		{
			tables.push(lines);
		}
	});
	return tables.length == 0 ? null : tables;
}

function tableCopyEscape(text)
{
	return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

document.addEventListener('copy', function(e)
{
	var tables = tableCopySelection();
	if (tables == null || e.clipboardData == null)
	{
		return;
	}
	var text = [];
	var html = [];
	for (var t = 0; t < tables.length; t++)
	{
		var rows = [];
		var htmlRows = [];
		for (var l = 0; l < tables[t].length; l++)
		{
			var line = tables[t][l];
			var tag = line.heading ? 'th' : 'td';
			rows.push(line.cells.join('\t'));
			htmlRows.push('<tr>' + line.cells.map(function(cell) { return '<' + tag + '>' + tableCopyEscape(cell) + '</' + tag + '>'; }).join('') + '</tr>');
		}
		text.push(rows.join('\n'));
		html.push('<table>' + htmlRows.join('') + '</table>');
	}
	e.clipboardData.setData('text/plain', text.join('\n\n'));
	e.clipboardData.setData('text/html', html.join('<br>'));
	e.preventDefault();
});

$(window).on('resize', function()
{		
	resizeTables($('body'));
});

var ws;
function getWsReadyState()
{
	return ws.readyState;
}
wsConnect();
