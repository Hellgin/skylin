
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
