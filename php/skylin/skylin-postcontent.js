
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
		if (el.classList != null && el.classList.contains('TipGroup'))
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
