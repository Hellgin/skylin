function binaryMessageReceived(message)
{
	var channel = new TextDecoder("utf-8").decode(message.slice(1,message[0]+1));
	var handler = channelHandlers[channel];
	if (handler)
	{
		handler(message.slice(message[0]+1,message.length));
	}
}

function wsConnect()
{
	if (typeof topAppId === "undefined")
	{
		return;
	}
	
	
	
	
	var loc = window.location, new_uri, port;

	if (typeof webSocketPortOverride === "undefined")
	{
		if (loc.protocol === "https:") {
		    new_uri = "wss:";
		    port = 443;
		} else {
		    new_uri = "ws:";
		    port = 80;
		}
	}
	else
	{
		new_uri = "ws:";
		port = webSocketPortOverride;
	}
	

	new_uri += "//" + loc.host + ":"+port;
	new_uri += loc.pathname + "SessionSocket";
	
	ws = new WebSocket(new_uri);

    		            ws.onopen = function () {
    		            	console.log("websocket connected");
    		                ws.send("CONNECTED,"+topAppId);
    		            };
    		            ws.onmessage = function (event) {
    		            	if (event.data instanceof Blob)
    		            	{
    		            		var arrayBuffer;
    		            		var fileReader = new FileReader();
    		            		fileReader.onload = function(event2) {
    		            		    binaryMessageReceived(new Uint8Array(event2.target.result));

    		            		};
    		            		fileReader.readAsArrayBuffer(event.data);
    		            	}
    		            	else if (event.data instanceof ArrayBuffer)
    		            	{
    		            		binaryMessageReceived(new Uint8Array(event.data));
    		            	}
    		            	else if (event.data == "ping")
    		            	{
    		            		ws.send("PING,"+topAppId);
    		            	}
    		            	else if(event.data == "FORCE_REFRESH")
    		            	{
    		            		window.location.reload();
    		            	}
    		            	else
    		            	{
    		            		response(event.data,null);
    		            	}
    		            };
    		            ws.onclose = function (event) {
    		                setTimeout(wsConnect,1000);
    		                
    		            };
    		        	ws.onerror = function(error) {
    		      		};

}

// A template's channel comes from its <skylin_channel> binding.
function wsChannelMessage(channel,message)
{
	if (typeof ws === 'undefined')
	{
		return false;
	}
	try
	{
		ws.send("AM,"+channel+","+message);
	}
	catch(err)
	{
		//console.log('error sending, recreating websocket connection');
		//ws.close();
		//wsConnect();
		return false;
	}
	return true;
}

function wsChannelBinaryMessage(channel,message)
{
	if (typeof ws === 'undefined')
	{
		return false;
	}
	try
	{
		if (!("TextEncoder" in window)) 
			  alert("Sorry, binary messages wont work, neccesary functions not supported in this browser");

		var enc = new TextEncoder(); // always utf-8
		var header = enc.encode("AM,"+channel);
		
		var combined = new Uint8Array(1 + header.length + message.length);
		combined[0] = header.length;
		combined.set(header, 1);
		combined.set(message,1 + header.length);
		

		ws.send(combined);
	}
	catch(err)
	{
		return false;
	}
	return true;
}


function getCookie(cname) {
    var name = cname + "=";
    var ca = document.cookie.split(';');
    for(var i=0; i<ca.length; i++) {
        var c = ca[i];
        while (c.charAt(0)==' ') c = c.substring(1);
        if (c.indexOf(name) == 0) return c.substring(name.length,c.length);
    }
    return "";
}

function setCookie(name,value,time) {
    var expires = "";
    if (time) {
        var date = new Date();
        date.setTime(time);
        expires = "; expires=" + date.toUTCString();
    }
    document.cookie = name + "=" + (value || "")  + expires + "; path=/";
}

function uuidv4() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function(c) {
    var r = Math.random() * 16 | 0, v = c == 'x' ? r : (r & 0x3 | 0x8);
    return v.toString(16);
  });
}

 var deviceId = getCookie("DEVICE_ID");
 if (deviceId == "")
 {
   deviceId = uuidv4();
   setCookie("DEVICE_ID",deviceId,2114427600000);
 }

function refreshListeners(com)
{
	for (var c in eventHandlers) 
	{
		if (eventHandlers.hasOwnProperty(c)) 
		{
			var coms = com.find(c).addBack(c);
			if (coms.length > 0)
			{
				for (var e in eventHandlers[c]) 
				{
					if (eventHandlers[c].hasOwnProperty(e)) 
					{	
						coms.on(e,eventHandlers[c][e]);
					}
				}
			}
		}
	}	
	
	//setTimeout(function(){ resizeTables(com); }, 10);
	window.requestAnimationFrame(function(){ resizeTables(com); });
	
}

function responseAndResizeTable(tableId)
{;
	return function(data,status)
	{
		response(data,status);
		resizeTable($('#'+tableId));
	}
}

function responseAndEnable(enable)
{
	return function(data,status)
	{
		$('#'+enable).attr("disabled",false);
		response(data,status);
	}
}

function response(data,status)
{
	var seperator = data.indexOf("-");
	var s = data.substring(0,seperator);
	var d = data.substring(seperator+1,data.length);
	
	
	
	s = s.split(",");
	var size = s[0];
	var sizes = s.slice(1,size+1);
	for (var i = 0; i < sizes.length;i++)
	{
		var message = d.substring(0,sizes[i]);
		var sep = message.indexOf(",");
		processMessage(message.substring(0,sep),message.substring(sep+1,data.length));
		d = d.substring(sizes[i],d.length);
	}	
	$("body").removeClass("sky-wait");
	if (futureFocus != null)
	{
		$('#'+futureFocus).focus();
		futureFocus = null;
	}
}

function setattr(s0,s1,s2)
{
	if (s1 == 'class')
	{
		var oldClassName = '.'+$("#"+s0).prop('class');	
		for (var key in eventHandlers[oldClassName]) 
		{
			if (eventHandlers[oldClassName].hasOwnProperty(key)) 
			{
				$("#"+s0).off(key);
			}
		}
	}
	$("#"+s0).attr(s1,s2);
	if (s1 == 'class')
	{
		for (var key in eventHandlers['.'+s2]) 
		{
			if (eventHandlers['.'+s2].hasOwnProperty(key)) 
			{
				$("#"+s0).on(key,eventHandlers['.'+s2][key]);
			}
		}
	}
}

function splitWithTail(value, separator, limit) {
    var pattern, startIndex, m, parts = [];

    if(!limit) {
        return value.split(separator);
    }

    if(separator instanceof RegExp) {
        pattern = new RegExp(separator.source, 'g' + (separator.ignoreCase ? 'i' : '') + (separator.multiline ? 'm' : ''));
    } else {
        pattern = new RegExp(separator.replace(/([.*+?^${}()|\[\]\/\\])/g, '\\$1'), 'g');
    }

    do {
        startIndex = pattern.lastIndex;
        if(m = pattern.exec(value)) {
            parts.push(value.substr(startIndex, m.index - startIndex));
        }
    } while(m && parts.length < limit - 1);
    parts.push(value.substr(pattern.lastIndex));

    return parts;
}

function decimalFormat(com,amount)
{
	amount = parseInt(amount);
	var pos = com.value.length-com.selectionStart
	var l = com.value.length;
	numberString = com.value.replace(/,/g, '');
	if (numberString.includes('.'))
	{
		var v = numberString.split('.');
		com.value = decimalFormatInternal(v[0],amount)+"."+v[1];
	}
	else
	{
		com.value = decimalFormatInternal(numberString,amount);
	}
	//if (com.value.charAt(pos-1) == ","){pos++};
	com.setSelectionRange(com.value.length-pos,com.value.length-pos);
}

function decimalFormatInternal(numberString,amount)
{
	var count = 0;
	for (var i = numberString.length-1;i > 0;i--)
	{
		count++;
		if (count == amount)
		{
			count = 0;
			numberString = numberString.substr(0, i) + "," + numberString.substr(i);
		}
	}
	return numberString;
}

/** Tables the page script sizes: frozen ones, and ones whose rows scroll inside them (setHeight, fillHeight). */
var SIZED_TABLES = '.sky-table_frozen, .sky-table[data-scroll]';

function resizeTables(com)
{
	$.each(com.find(SIZED_TABLES).addBack(SIZED_TABLES), function( i, table ) 
	{		
		resizeTable(table);
	});
}

function resizeTable(table)
{
	table = $(table)[0];
	// a table replaced before its resize ran (the browser holds frames back while the tab is in the background) is off the page
	if (table == null || !table.isConnected)
	{
		return;
	}
	// shown again (a tab, a splitter) where nothing it is sized by has changed: sizing it again only lays it out again
	var fit = tableFit(table);
	if (fit != null && fit === table.skylinFit)
	{
		restoreTableScroll(table);
		return;
	}
	table.skylinFit = fit;
	var parts = null;
	if (table.classList.contains('sky-table_frozen'))
	{
		parts = frozenParts(table);
		resizeFrozenTable(table, parts);
	}
	if (table.hasAttribute('data-fill'))
	{
		fillTableHeight(table);
	}
	if (parts != null && parts.bar != null)
	{
		placeFrozenBar(parts);
	}
	restoreTableScroll(table);
}

/**
 * What resizeTable sizes a table by, as one string: the width of its parent and of the window, the height of the
 * window, the full height of its rows, and with fillHeight the height of the page area and where the rows start in it.
 * Only reads, so it costs no layout beyond the one the browser does anyway. Null while the table is not displayed.
 */
function tableFit(table)
{
	if (table.getClientRects().length == 0)
	{
		return null;
	}
	var fit = [table.parentNode.getBoundingClientRect().width, window.innerWidth, window.innerHeight];
	var cols = tableCols(table);
	for (var i = 0; i < cols.length; i++)
	{
		fit.push(cols[i].scrollHeight);
	}
	if (table.hasAttribute('data-fill') && cols.length > 0)
	{
		var scroller = scrollingAncestor(table);
		var view = scroller != null ? scroller : (document.compatMode == 'BackCompat' ? document.body : document.documentElement);
		var scrolled = scroller != null ? scroller.scrollTop - scroller.getBoundingClientRect().top : window.pageYOffset;
		fit.push(view.clientHeight, Math.round(cols[0].getBoundingClientRect().top + scrolled));
	}
	return fit.join(' ');
}

/**
 * The parts of a frozen table: the rows areas of its two halves (left, rightCol), the sideways scrolling half (right)
 * and the scrollbar both halves' rows follow (bar, only with setHeight or fillHeight). Null for other markup.
 */
function frozenParts(table)
{
	var body = $(table).children('.sky-table_frozen_body');
	if (body.length == 0)
	{
		return null;
	}
	var right = body.children('.sky-table_frozen_row');
	return {
		left: body.children('.sky-table_frozen_left').children('.sky-container').children('.sky-table-col')[0] || null,
		right: right[0] || null,
		rightCol: right.children('.sky-container').children('.sky-table-col')[0] || null,
		bar: body.children('.sky-table_frozen_bar').children('.sky-table_frozen_vscroll')[0] || null
	};
}

/** The rows areas of a table: one, or the two halves of a frozen table. */
function tableCols(table)
{
	if (table.classList.contains('sky-table_frozen'))
	{
		var parts = frozenParts(table);
		return parts == null ? [] : [parts.left, parts.rightCol].filter(function(col) { return col != null; });
	}
	return $(table).children('.sky-container').children('.sky-table-col').toArray();
}

var skylinScrollbarWidth = null;

/** The width of a scrollbar, at least 12 pixels so an overlay scrollbar (which takes none) can still be grabbed. */
function scrollbarWidth()
{
	if (skylinScrollbarWidth == null)
	{
		var probe = document.createElement('div');
		probe.style.cssText = 'position:absolute;top:-9999px;width:100px;height:100px;overflow:scroll';
		document.body.appendChild(probe);
		skylinScrollbarWidth = probe.offsetWidth - probe.clientWidth;
		document.body.removeChild(probe);
	}
	return Math.max(skylinScrollbarWidth, 12);
}

/** The nearest ancestor that scrolls vertically, or null for the window. */
function scrollingAncestor(el)
{
	for (var p = el.parentElement; p != null && p !== document.body && p !== document.documentElement; p = p.parentElement)
	{
		var overflow = window.getComputedStyle(p).overflowY;
		if (overflow == 'auto' || overflow == 'scroll')
		{
			return p;
		}
	}
	return null;
}

/**
 * fillHeight: the rows take the visible height of the page area (the scrolling ancestor, or the window) from where
 * they start, less what the table has below them (paging, the sideways scrollbar), but at least data-fill pixels. It is
 * measured from the top of the page area's content, so it comes out the same however far the page is scrolled.
 */
function fillTableHeight(table)
{
	var cols = tableCols(table);
	if (cols.length == 0 || table.getClientRects().length == 0)
	{
		return;
	}
	var scroller = scrollingAncestor(table);
	var viewTop = 0;
	// pages without a doctype are in quirks mode, where the body, not the html element, reports the window's height
	var viewHeight = (document.compatMode == 'BackCompat' ? document.body : document.documentElement).clientHeight;
	var scrolled = window.pageYOffset;
	if (scroller != null)
	{
		viewTop = scroller.getBoundingClientRect().top + scroller.clientTop;
		// stopping above its bottom padding keeps the element from scrolling a little for that padding
		viewHeight = scroller.clientHeight - (parseFloat(window.getComputedStyle(scroller).paddingBottom) || 0);
		scrolled = scroller.scrollTop;
	}
	var colsBottom = 0;
	for (var i = 0; i < cols.length; i++)
	{
		colsBottom = Math.max(colsBottom, cols[i].getBoundingClientRect().bottom);
	}
	var top = cols[0].getBoundingClientRect().top - viewTop + scrolled;
	var below = table.getBoundingClientRect().bottom - colsBottom;
	var height = Math.max(parseInt(table.getAttribute('data-fill'), 10) || 0, Math.floor(viewHeight - top - below - 4));
	for (var i = 0; i < cols.length; i++)
	{
		cols[i].style.maxHeight = height + 'px';
	}
}

/** Lines the frozen table's scrollbar up with the rows (below the headings) and gives it the rows' full height to scroll. */
function placeFrozenBar(parts)
{
	var col = parts.rightCol || parts.left;
	if (col == null)
	{
		return;
	}
	var bar = parts.bar;
	bar.style.marginTop = Math.max(0, col.getBoundingClientRect().top - bar.parentNode.getBoundingClientRect().top) + 'px';
	bar.style.height = col.clientHeight + 'px';
	bar.firstChild.style.height = Math.max(parts.left ? parts.left.scrollHeight : 0, parts.rightCol ? parts.rightCol.scrollHeight : 0) + 'px';
	syncFrozenRows(parts, bar.scrollTop);
}

/** Scrolls the rows of both halves of a frozen table to top. */
function syncFrozenRows(parts, top)
{
	if (parts.left != null)
	{
		parts.left.scrollTop = top;
	}
	if (parts.rightCol != null)
	{
		parts.rightCol.scrollTop = top;
	}
}

/** Where the tables in el (el itself included) are scrolled to, so a table rendered again in its place starts there. */
var tableScrolls = {};
function saveTableScrolls(el)
{
	$(el).find(SIZED_TABLES).addBack(SIZED_TABLES).each(function(i, table)
	{
		if (table.id == '')
		{
			return;
		}
		var scroll = {left: 0, top: 0};
		if (table.classList.contains('sky-table_frozen'))
		{
			var parts = frozenParts(table);
			if (parts == null)
			{
				return;
			}
			scroll.left = parts.right != null ? parts.right.scrollLeft : 0;
			scroll.top = parts.bar != null ? parts.bar.scrollTop : 0;
		}
		else
		{
			var col = tableCols(table)[0];
			scroll.top = col != null ? col.scrollTop : 0;
		}
		if (scroll.left > 0 || scroll.top > 0)
		{
			tableScrolls[table.id] = scroll;
		}
	});
}

function restoreTableScroll(table)
{
	var scroll = tableScrolls[table.id];
	if (scroll == null)
	{
		return;
	}
	delete tableScrolls[table.id];
	if (table.classList.contains('sky-table_frozen'))
	{
		var parts = frozenParts(table);
		if (parts == null)
		{
			return;
		}
		if (parts.right != null)
		{
			parts.right.scrollLeft = scroll.left;
		}
		if (parts.bar != null)
		{
			parts.bar.scrollTop = scroll.top;
			syncFrozenRows(parts, parts.bar.scrollTop);
		}
	}
	else
	{
		var col = tableCols(table)[0];
		if (col != null)
		{
			col.scrollTop = scroll.top;
		}
	}
}

function resizeFrozenTable(table, parts)
{
	var barWidth = 0;
	if (parts != null && parts.bar != null)
	{
		parts.bar.style.width = scrollbarWidth() + 'px';
		barWidth = parts.bar.parentNode.offsetWidth;
	}
	var width = $(table).width();
	var heightPlaceHolder = document.createElement('div');
	table.parentNode.insertBefore(heightPlaceHolder, table);
	heightPlaceHolder.style.height = $(table).height() + 'px';
	var oldDisplay = table.style.display;
	table.style.display = 'none';
	var width = Math.min(width,$(table).parent().width());
	heightPlaceHolder.parentNode.removeChild(heightPlaceHolder);
	table.style.display = oldDisplay;

	
	width = width - 2 - barWidth;//-2 prevents extra horizontal scrollbar from forming in certian setups. Not sure why. 
	var totalwidth = $(table).attr("totalwidth");
	var leftwidth = $(table).attr("leftwidth");
	totalwidth = Math.min(width,totalwidth);
	var newRightwidth = Math.max($(table).attr("minrightwidth"),totalwidth-leftwidth);
	var navLength = parseInt(leftwidth) + parseInt(newRightwidth) + barWidth;
	newRightwidth = newRightwidth - $(table).attr("paddingRight");
	$(table).find(".sky-table_frozen_row").css({"width":newRightwidth});
	$(table).find(".sky-nav").css({"width":navLength});
}

function download(link)
{
	document.getElementById('download_iframe').src = link;
}

var test = false;
function processMessage(type,message)
{
	if (type == 'setdiv')
	{
		var seperator = message.indexOf("-");
		//var id = "#"+message.substring(0,seperator);
		var id = message.substring(0,seperator);
		var el = document.getElementById(id);
		// not on the page (a deferred TipGroup tooltip that has not loaded): the rest of the response still applies
		if (el == null)
		{
			return;
		}
		saveTableScrolls(el);
		var value = message.substring(seperator+1,message.length);
		var newCom = $(value);
		// an editable field (TextField, ChoiceLov) renders inside its own tip, which the new markup brings again
		var tip = el.parentNode;
		$(tip != null && tip.id == id + '_tip' ? tip : el).replaceWith(newCom);
		refreshListeners(newCom);
	}
	if (type == 'setparentdiv')
	{
		var seperator = message.indexOf("-");
		var id = "#"+message.substring(0,seperator);
		var value = message.substring(seperator+1,message.length);
		var newCom = $(value);
		saveTableScrolls($(id).parent());
		$(id).parent().replaceWith(newCom);
		refreshListeners(newCom);
	}
	if (type == 'append')
	{
		var seperator = message.indexOf("-");
		var id = "#"+message.substring(0,seperator);
		var value = message.substring(seperator+1,message.length);
		var newCom = $(value);
		$(id).append(newCom);
		refreshListeners(newCom);
	}
	if (type == 'appendtofirstchild')
	{
		var seperator = message.indexOf("-");
		var id = "#"+message.substring(0,seperator);
		var value = message.substring(seperator+1,message.length);
		var newCom = $(value);
		$(id).children().first().append(newCom);
		refreshListeners(newCom);
	}
	else if (type == 'setprop')
	{
		//var s = message.split(',');
		var s = splitWithTail(message,',',3);

		setTimeout(function() 
		{ 
			if (s[1] == 'class')
			{
				var oldClassName = '.'+$("#"+s[0]).prop('class');	
				for (var key in eventHandlers[oldClassName]) 
				{
					if (eventHandlers[oldClassName].hasOwnProperty(key)) 
					{
						$("#"+s[0]).off(key);
					}
				}
			}
			$("#"+s[0]).prop(s[1],s[2]);
			if (s[1] == 'class')
			{
				for (var key in eventHandlers['.'+s[2]]) 
				{
					if (eventHandlers['.'+s[2]].hasOwnProperty(key)) 
					{
						$("#"+s[0]).on(key,eventHandlers['.'+s[2]][key]);
					}
				}
			}
		}, 0);
	}
	else if (type == 'setattr')
	{
		//var s = message.split(',');
		var s = splitWithTail(message,',',3);
		setattr(s[0],s[1],s[2]);
	}
	else if (type == 'displaymsg')
	{
		if (!$('#sk_message').length)       
		{
			var markup = '	<div id="sk_message" class="sky-modalDialog">\
								<div>\
									<table id ="sk_message_list"></table>\
									<button id="sk_message_ok_button" type="submit" class="sky-message_ok_button" value="create">OK</button>\
								</div>\
							</div>';

			$(document.body).append(markup);
			setTimeout(function() { 
				$("#sk_message").prop("class","sky-modalDialog sky-modalDialog-open");
			}, 0);
			
			$("#sk_message_ok_button").on('click',function(){
																$("#sk_message").remove();
																$previousFocus.focus();
															});
			$("#sk_message_ok_button").on('focusout',function(){
																$("#sk_message_ok_button").focus();
															});
			$previousFocus = $(':focus');
			$("#sk_message_ok_button").focus();
		}

		var seperator = message.indexOf(",");
		var type =  message.substring(0,seperator);
		var value = message.substring(seperator+1,message.length);
		if (['info', 'warn', 'error', 'fatal'].indexOf(type) < 0)
			type = 'error';

		// A message with the same type and text as one the open dialog already shows is not shown again.
		var list = $("#sk_message_list");
		var shown = list.data('shown');
		if (shown == null)
		{
			shown = {};
			list.data('shown', shown);
		}
		var key = type + ',' + value;
		if (!Object.prototype.hasOwnProperty.call(shown, key))
		{
			shown[key] = true;
			// The message is text, never markup; a line break in it starts a new line.
			var row = $('<tr>');
			$('<td>').append($('<img>', { src: 'skylin/images/' + type + '.png', height: 16, width: 16, alt: type })).appendTo(row);
			$('<td>').css({ 'max-width': '380px', 'word-wrap': 'break-word', 'white-space': 'pre-line' })
				.text('\u00a0' + value).appendTo(row);
			list.append(row);
		}
	}
	else if (type == 'openwindow')
	{
		var nameAt = message.lastIndexOf('||');
		if (nameAt >= 0)
		{
			var url = message.substring(0, nameAt);
			// A window name cannot contain spaces. Chrome opens nothing when it does.
			var name = message.substring(nameAt + 2).replace(/\s+/g, '_');
			var opened = null;
			try { opened = window.open(url, name); } catch (e) { opened = null; }
			if (!opened)
				window.open(url);
		}
		else
		{
			window.open(message);
		}
	}
	else if (type == 'locationwindow')
	{
		window.location.assign(message);
	}
	else if (type == 'settitle')
	{
		document.title = message;
	}
	else if (type == 'click')
	{
		$("#"+message).click();
	}
	else if (type == 'reload')
	{
		window.location.reload();
	}
	else if (type == 'download')
	{
		download(message);
	}
	else if (type == 'focus')
	{
		var myElem = document.getElementById(message);
		if (myElem === null){
			futureFocus = message;
		}
		else
		{
			$('#'+message).focus();
			futureFocus = null;
		}
	}
	else if (type == 'seturl')
	{
		history.pushState({}, null, message);
	}
	else if (type == 'custom')
	{
		var s = splitWithTail(message,',',2);
		var handler = channelHandlers[s[0]];
		if (handler)
		{
			handler(s[1]);
		}
	}
	else if (type == 'scrolltobottom')
	{
		var myElem = document.getElementById(message);
		if (myElem !== null){
			myElem.scrollTop = myElem.scrollHeight;
		}
	}
	else if (type == 'setCookie')
	{
		var s = splitWithTail(message,';',3);
		setCookie(s[0],s[1],s[2],'/');
	}
	else if (type == 'postmessage')
	{
		var s = splitWithTail(message,',',2);
		var frame = document.getElementById(s[0]).firstElementChild;
		frame.contentWindow.postMessage(s[1],'*');
	}
	else if (type == 'requestFullscreen')
	{
		var myElem = document.getElementById(message);
		if (myElem !== null){
			myElem.requestFullscreen();
		}
	}
	else if (type == 'toggleFullscreen')
	{
		var myElem = document.getElementById(message);

		if (myElem !== null){
			if (document.fullscreenElement == myElem)
			{
				document.exitFullscreen();
			}
			else
			{
				myElem.requestFullscreen();
			}
		}
	}
}

function strEndsWith(str, suffix) {
    return str.match(suffix+"$")==suffix;
}

// One handler per channel: registering again, as a template's script does when it renders again, replaces it.
var channelHandlers = Object.create(null);
function registerChannel(channel,func)
{
	channelHandlers[channel] = func;
}

function deregisterChannel(channel)
{
	delete channelHandlers[channel];
}

function messageChannel(channel,message)
{
	var m = {"channel":channel,"message":message};
	
	var xhr = new XMLHttpRequest();
	xhr.open("POST", "restless.php?com.distantmelody.framework.skylin.services.builtin.MessageAM", true);
	xhr.setRequestHeader('Content-Type', 'text/plain');
	xhr.send(JSON.stringify(m));
}

var ctrlDown = false;
$(document).keydown(function(e)
	    {
	        if (e.keyCode == 17) ctrlDown = true;
	    }).keyup(function(e)
	    {
	        if (e.keyCode == 17) ctrlDown = false;
	    });

var hoverInfoWidth;
var futureFocus;





var ajaxurl = 'skylin/Response.php',
data =  {'flush': ''};
$.post(ajaxurl, data,response);


$(document).on("keydown", function (e) {//prevents backspace back navigation
	if (e.which === 8 && !$(e.target).is("input:not([readonly]):not([type=radio]):not([type=checkbox]), textarea, [contentEditable], [contentEditable=true]")) {
		e.preventDefault();
	}
});



eventHandlers = {};
eventHandlers['.sky-button'] = {};
eventHandlers['.sky-button']['click'] = function()
{
	if ($(this).attr("action_name") !== 'undefined')
	{
		if ($('[block_action="'+$(this).attr("action_name")+'"]').length > 0)
		{
			return;
		}
	}
	$("body").addClass("sky-wait");
	$(this).attr("disabled",true);
    var ajaxurl = 'skylin/Button.php',
    data =  {'click': $(this).attr("id")};
	$.post(ajaxurl, data,responseAndEnable($(this).attr("id")));
};

eventHandlers['.sky-group'] = {};
eventHandlers['.sky-group']['click'] = function()
{
	var clickable = $(this).attr('clickable');
	if (typeof clickable !== typeof undefined && clickable !== false) 
	{
		if ($(this).attr("action_name") !== 'undefined')
		{
			if ($('[block_action="'+$(this).attr("action_name")+'"]').length > 0)
			{
				return;
			}
		}
        var ajaxurl = 'skylin/Group.php',
        data =  {'clickGroup': $(this).attr("id")};
        $.post(ajaxurl, data,response);
	}
};

eventHandlers['.sky-button_image'] = {};
eventHandlers['.sky-button_image']['click'] = eventHandlers['.sky-button']['click']

eventHandlers['.sky-LinkTextField'] = {};
eventHandlers['.sky-LinkTextField']['click'] = function()
{
	if ($(this).attr("action_name") !== 'undefined')
	{
		if ($('[block_action="'+$(this).attr("action_name")+'"]').length > 0)
		{
			return;
		}
	}
	$("body").addClass("sky-wait");
	$(this).attr("disabled",true);
    var ajaxurl = 'skylin/TextField.php',
    data =  {'linkClick': $(this).attr("id")};
	$.post(ajaxurl, data,responseAndEnable($(this).attr("id")));
};	

eventHandlers['.sky-search_lov_button'] = {};
eventHandlers['.sky-search_lov_button']['click'] = function()
{
	if ($(this).attr("action_name") !== 'undefined')
	{
		if ($('[block_action="'+$(this).attr("action_name")+'"]').length > 0)
		{
			return;
		}
	}
	$("body").addClass("sky-wait");
	$(this).attr("disabled",true);
    var ajaxurl = 'skylin/SearchLov.php',
    data =  {'searchLovClick': $(this).attr("id")};
	$.post(ajaxurl, data,responseAndEnable($(this).attr("id")));
};	

eventHandlers['.sky-TextField'] = {};
eventHandlers['.sky-TextField']['change'] = function(event)
{
	var value = $(this).val();
	if ($(this).attr("sk_type") == 'number')
	{
		value = value.replace(/,/g, '');
		if ($(this).attr("place_value_commas") > 0)
		{
			var com = this;
			decimalFormat(com,$(this).attr("place_value_commas"));
		}
	}
    var ajaxurl = 'skylin/TextField.php',
    data =  {'change': $(this).attr("id")+","+value};
    $(this).parent().prop('class','sky-TextField_tip_disabled');
    $.post(ajaxurl, data,response);
};
eventHandlers['.sky-TextField']['mousedown'] = function(event)
{
	if (event.target.getAttribute("draggablecontainer") != null)
	{
		document.getElementById(event.target.getAttribute("draggablecontainer")).draggable = false;
	}
}
eventHandlers['.sky-TextField']['mouseup'] = function(event)
{
	if (event.target.getAttribute("draggablecontainer") != null)
	{
		document.getElementById(event.target.getAttribute("draggablecontainer")).draggable = true;
	}
}
eventHandlers['.sky-TextField']['mouseleave'] = eventHandlers['.sky-TextField']['mouseup'];


eventHandlers['.sky-TextFieldMulti'] = {};
eventHandlers['.sky-TextFieldMulti']['change'] = function(event)
{
    var ajaxurl = 'skylin/TextField.php',
    data =  {'change': $(this).attr("id")+","+$(this).val()};
    $(this).parent().prop('class','sky-TextField_tip_disabled');
    $.post(ajaxurl, data,response);
};

eventHandlers['.sky-DateField'] = {};
eventHandlers['.sky-DateField']['change'] = function(event)
{	
	var ajaxurl = 'skylin/Date.php',
    data =  {'changeDate': $(this).parent().parent().attr("id")+","+$(this).val()};
	$(this).parent().prop('class','sky-TextField_tip_disabled');
    $.post(ajaxurl, data,response);
};
/* Enter sends the value and runs the action (setActionE), as in a TextField. */
eventHandlers['.sky-DateField']['keydown'] = function(e)
{
	if (e.keyCode != 13)
	{
		return;
	}
	e.preventDefault();
	e.stopPropagation();
	if (datePicker != null && datePicker.field === this)
	{
		closeDatePicker(false);
	}
	var ajaxurl = 'skylin/Date.php',
	data = {'changeDate': $(this).parent().parent().attr("id")+","+$(this).val(),
		'dateEnter': ''};
	$(this).parent().prop('class','sky-TextField_tip_disabled');
	$.post(ajaxurl, data,response);
};
eventHandlers['.sky-DateField']['keyup'] = function(e)
{
	if (e.keyCode == 13)
	{
		e.stopPropagation();
	}
};

eventHandlers['.sky-calendarButton'] = {};
eventHandlers['.sky-calendarButton']['click'] = function(event)
{
	event.preventDefault();
	var field = document.getElementById(this.id.substr(0, this.id.length - '_calendarbutton'.length) + '_field');
	if (datePicker != null && datePicker.field === field)
	{
		closeDatePicker(true);
		return;
	}
	openDatePicker(field, this);
};

/*
 * The calendar of a Date field (Vanilla Calendar Pro), opened by its calendar button only. It lives in a popup on the
 * body, so a table cell cannot clip it, and is destroyed when it closes. The text field holds the value: the calendar
 * starts from it, writes the picked date (and time) into it, and on closing sends one change, as typing does. With
 * sk_time="1" Skylin adds a seconds box and slider next to the calendar's hour and minute controls.
 */
var datePicker = null;
var DATE_MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function datePad(n)
{
	return (n < 10 ? '0' : '') + n;
}

/* 'dd-MMM-yyyy', with ' HH:mm' or ' HH:mm:ss' after it, as Date.php writes the field; null for anything else. */
function parseDateValue(text)
{
	var m = /^\s*(\d{1,2})-([A-Za-z]{3})-(\d{4})(?:\s+(\d{1,2}):(\d{2})(?::(\d{2}))?)?\s*$/.exec(text || '');
	if (m == null)
	{
		return null;
	}
	var month = -1;
	for (var i = 0; i < 12; i++)
	{
		if (DATE_MONTHS[i].toLowerCase() == m[2].toLowerCase())
		{
			month = i;
		}
	}
	if (month < 0)
	{
		return null;
	}
	return {year: +m[3], month: month, day: +m[1], hours: m[4] == null ? 0 : +m[4], minutes: m[5] == null ? 0 : +m[5],
		seconds: m[6] == null ? 0 : +m[6]};
}

function formatDateValue(v, precision)
{
	var text = datePad(v.day) + '-' + DATE_MONTHS[v.month] + '-' + v.year;
	if (precision >= 0)
	{
		text += ' ' + datePad(v.hours) + ':' + datePad(v.minutes);
	}
	if (precision >= 1)
	{
		text += ':' + datePad(v.seconds);
	}
	return text;
}

function openDatePicker(field, button)
{
	closeDatePicker(true);
	if (field == null || field.disabled || field.readOnly)
	{
		return;
	}
	var precision = field.hasAttribute('sk_time') ? parseInt(field.getAttribute('sk_time'), 10) : -1;
	var value = parseDateValue(field.value);
	var popup = document.createElement('div');
	popup.setAttribute('data-skylin-date-picker', '');
	document.body.appendChild(popup);
	var picker = {field: field, button: button, popup: popup, precision: precision, original: field.value,
		value: value || {year: null, month: 0, day: 1, hours: 0, minutes: 0, seconds: 0}};
	var options = {
		firstWeekday: 1,
		selectedTheme: 'light',
		dateMin: '1900-01-01',
		enableDateToggle: false,
		onClickDate: function(self)
		{
			var day = self.context.selectedDates[0];
			if (day == null)
			{
				return;
			}
			var parts = day.split('-');
			picker.value.year = +parts[0];
			picker.value.month = +parts[1] - 1;
			picker.value.day = +parts[2];
			writeDatePicker(picker);
			if (precision < 0)
			{
				setTimeout(function() { if (datePicker === picker) closeDatePicker(true); }, 0);
			}
		}
	};
	if (value != null)
	{
		options.selectedDates = [value.year + '-' + datePad(value.month + 1) + '-' + datePad(value.day)];
		options.selectedMonth = value.month;
		options.selectedYear = value.year;
	}
	if (precision >= 0)
	{
		options.selectionTimeMode = 24;
		options.selectedTime = datePad(picker.value.hours) + ':' + datePad(picker.value.minutes);
		options.onChangeTime = function(self, event, isError)
		{
			if (isError)
			{
				return;
			}
			picker.value.hours = +self.context.selectedHours;
			picker.value.minutes = +self.context.selectedMinutes;
			writeDatePicker(picker);
		};
	}
	picker.calendar = new VanillaCalendarPro.Calendar(popup, options);
	picker.calendar.init();
	if (precision >= 0)
	{
		decorateDatePickerTime(picker);
		picker.observer = new MutationObserver(function() { decorateDatePickerTime(picker); });
		picker.observer.observe(popup, {childList: true, subtree: true});
	}
	datePicker = picker;
	placeDatePicker();
	document.addEventListener('mousedown', datePickerOutside, true);
	document.addEventListener('keydown', datePickerKey, true);
	document.addEventListener('scroll', placeDatePicker, true);
	window.addEventListener('resize', placeDatePicker);
}

/* Until a day is picked the field keeps its text; the time picked so far goes in with the day. */
function writeDatePicker(picker)
{
	if (picker.value.year != null)
	{
		picker.field.value = formatDateValue(picker.value, picker.precision);
	}
}

/* What Skylin adds to the calendar's time part: the seconds (includeTime(1)) and an up and a down arrow on each box. The
   calendar redraws its time part now and then, so this runs again whenever the popup changes and adds only what is
   missing. */
function decorateDatePickerTime(picker)
{
	if (picker.precision >= 1)
	{
		addDatePickerSeconds(picker);
	}
	var boxes = picker.popup.querySelectorAll('[data-vc-time="content"] [data-vc-time-input]');
	for (var i = 0; i < boxes.length; i++)
	{
		var input = boxes[i].querySelector('input');
		if (input != null && boxes[i].querySelector('[data-skylin-step]') == null)
		{
			var unit = boxes[i].getAttribute('data-vc-time-input');
			boxes[i].insertBefore(datePickerStepButton(picker, unit, 1), input);
			boxes[i].appendChild(datePickerStepButton(picker, unit, -1));
		}
	}
}

/* Moves the unit's slider one up or down, round from the end to the start, and lets the slider's own handler take it. */
function datePickerStepButton(picker, unit, step)
{
	var button = document.createElement('button');
	button.type = 'button';
	button.tabIndex = -1;
	button.setAttribute('data-skylin-step', String(step));
	button.setAttribute('aria-label', (step > 0 ? 'Increase ' : 'Decrease ') + unit + 's');
	button.addEventListener('click', function(event)
	{
		event.preventDefault();
		var range = picker.popup.querySelector('[data-vc-time-range="' + unit + '"] input');
		if (range == null || range.disabled)
		{
			return;
		}
		var min = +range.min;
		var max = +range.max;
		var next = +range.value + step;
		range.value = String(next > max ? min : next < min ? max : next);
		range.dispatchEvent(new Event('input', {bubbles: true}));
	});
	return button;
}

/* The seconds box and slider, made like the calendar's own minute controls. */
function addDatePickerSeconds(picker)
{
	var content = picker.popup.querySelector('[data-vc-time="content"]');
	var ranges = picker.popup.querySelector('[data-vc-time="ranges"]');
	var minute = content == null ? null : content.querySelector('[data-vc-time-input="minute"]');
	if (minute == null || ranges == null)
	{
		return;
	}
	var oldBox = content.querySelector('[data-vc-time-input="second"]');
	var oldRange = ranges.querySelector('[data-vc-time-range="second"]');
	if (oldBox != null && oldRange != null)
	{
		return;
	}
	if (oldBox != null)
	{
		oldBox.parentNode.removeChild(oldBox);
	}
	if (oldRange != null)
	{
		oldRange.parentNode.removeChild(oldRange);
	}
	content.parentNode.setAttribute('data-skylin-seconds', '');
	var box = document.createElement('div');
	box.className = minute.className;
	box.setAttribute('data-vc-time-input', 'second');
	var input = document.createElement('input');
	input.type = 'text';
	input.name = 'second';
	input.maxLength = 2;
	input.setAttribute('aria-label', 'Seconds');
	input.value = datePad(picker.value.seconds);
	box.appendChild(input);
	minute.parentNode.insertBefore(box, minute.nextSibling);
	var minuteRange = ranges.querySelector('[data-vc-time-range="minute"]');
	var rangeBox = document.createElement('div');
	rangeBox.className = minuteRange == null ? '' : minuteRange.className;
	rangeBox.setAttribute('data-vc-time-range', 'second');
	var range = document.createElement('input');
	range.type = 'range';
	range.min = '0';
	range.max = '59';
	range.step = '1';
	range.setAttribute('aria-label', 'Seconds');
	range.value = String(picker.value.seconds);
	rangeBox.appendChild(range);
	ranges.appendChild(rangeBox);
	range.addEventListener('input', function()
	{
		picker.value.seconds = +range.value;
		input.value = datePad(picker.value.seconds);
		writeDatePicker(picker);
	});
	input.addEventListener('input', function()
	{
		input.value = input.value.replace(/\D/g, '');
		var s = input.value === '' ? NaN : +input.value;
		if (s >= 0 && s <= 59)
		{
			picker.value.seconds = s;
			range.value = String(s);
			writeDatePicker(picker);
		}
	});
	input.addEventListener('blur', function() { input.value = datePad(picker.value.seconds); });
}

/* Under the field, or above it when there is no room below; a picker whose field a refresh replaced closes. */
function placeDatePicker()
{
	var picker = datePicker;
	if (picker == null)
	{
		return;
	}
	if (!document.body.contains(picker.field))
	{
		closeDatePicker(false);
		return;
	}
	var r = picker.field.getBoundingClientRect();
	var height = picker.popup.offsetHeight;
	var width = picker.popup.offsetWidth;
	var top = r.bottom + 2;
	if (top + height > window.innerHeight && r.top - height - 2 >= 0)
	{
		top = r.top - height - 2;
	}
	var left = Math.max(0, Math.min(r.left, window.innerWidth - width));
	picker.popup.style.top = (top + window.pageYOffset) + 'px';
	picker.popup.style.left = (left + window.pageXOffset) + 'px';
}

function datePickerOutside(event)
{
	var picker = datePicker;
	if (picker != null && !picker.popup.contains(event.target) && !picker.button.contains(event.target))
	{
		closeDatePicker(true);
	}
}

/* Escape puts the value back as it was and closes the calendar without a change. */
function datePickerKey(event)
{
	if (datePicker != null && event.key === 'Escape')
	{
		event.preventDefault();
		event.stopPropagation();
		var field = datePicker.field;
		field.value = datePicker.original;
		closeDatePicker(false);
		field.focus();
	}
}

/* With send, a field the calendar changed sends its change, as typing does. */
function closeDatePicker(send)
{
	var picker = datePicker;
	if (picker == null)
	{
		return;
	}
	datePicker = null;
	document.removeEventListener('mousedown', datePickerOutside, true);
	document.removeEventListener('keydown', datePickerKey, true);
	document.removeEventListener('scroll', placeDatePicker, true);
	window.removeEventListener('resize', placeDatePicker);
	if (picker.observer != null)
	{
		picker.observer.disconnect();
	}
	// destroy() puts a copy of the popup, as it was before init(), in its place
	picker.calendar.destroy();
	[picker.popup, picker.calendar.context.mainElement].forEach(function(el)
	{
		if (el != null && el.parentNode != null)
		{
			el.parentNode.removeChild(el);
		}
	});
	if (send && picker.field.value !== picker.original && document.body.contains(picker.field))
	{
		picker.field.dispatchEvent(new Event('change', {bubbles: true}));
	}
}

eventHandlers['.sky-TextField']['keydown'] = function(e)
{
	if (e.keyCode == 13) 
	{
		var value = $(this).val();
		if ($(this).attr("sk_type") == 'number')
		{
			value = value.replace(/,/g, '');
			if ($(this).attr("place_value_commas") > 0)
			{
				var com = this;
				decimalFormat(com,$(this).attr("place_value_commas"));
			}
		}
		var ajaxurl = 'skylin/TextField.php',
        data =  {'change': $(this).attr("id")+","+value,
        		 'linkClick': $(this).attr("id")};
        $.post(ajaxurl, data,response);
		var ajaxurl = 'skylin/TextField.php';
		e.preventDefault();
		e.stopPropagation();//perhaps add this in more places.
	}
	if ($(this).attr("sk_type") == 'number')
	{
		if (!ctrlDown && e.keyCode != 17 && $(this).attr("place_value_commas") > 0)
		{
			var com = this;
			var p = $(this).attr("place_value_commas");
			setTimeout(function(){ decimalFormat(com,p);}, 0);
		}
		// Allow: backspace, delete, tab, escape, enter - and .
		if ($.inArray(e.keyCode, [46, 8, 9, 27, 13, 110, 189, 190, 109]) !== -1 ||
			 // Allow: Ctrl+A
			(e.keyCode == 65 && e.ctrlKey === true) || 
			 // Allow: home, end, left, right, down, up
			(e.keyCode >= 35 && e.keyCode <= 40)) {
				 // let it happen, don't do anything
				 return;
		}
		//var ctrlKey = 17, vKey = 86, cKey = 67;
		// Ensure that it is a number and stop the keypress
		if ((e.shiftKey || (e.keyCode < 48 || e.keyCode > 57)) && (e.keyCode < 96 || e.keyCode > 105) && e.keyCode != 17 && e.keyCode != 86 && e.keyCode != 67) {
			e.preventDefault();
		}
		if ((e.keyCode == 86 || e.keyCode == 67) && !ctrlDown)
		{
			e.preventDefault();
		}
	}	
};
eventHandlers['.sky-TextField']['keyup'] = function(e)
{
	if (e.keyCode == 13) 
	{
		e.stopPropagation();
	}
}

eventHandlers['.sky-table-row-hover'] = {};
eventHandlers['.sky-table-row-hover']['mouseleave'] = function(event)
{
	id = $(this).attr("id");
	if (id)
	{
		suffix = "_right";
		if (id.indexOf(suffix, id.length - suffix.length) !== -1)
		{
			id = id.substring(0,id.length-suffix.length);
		}
		setattr(id,'class','sky-table-row');
		setattr(id+"_right",'class','sky-table-row');
	}
};

eventHandlers['.sky-table-row-hover']['click'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).attr("id");
	suffix = "_right";
	if (id.indexOf(suffix, id.length - suffix.length) !== -1)
	{
		id = id.substring(0,id.length-suffix.length);
	}
	data =  {'selectRow': id};
	$.post(ajaxurl, data,response);
};

eventHandlers['.sky-table-row'] = {};
eventHandlers['.sky-table-row']['mouseover'] = function(event)
{
	id = $(this).attr("id");
	if (id)
	{
		suffix = "_right";
		if (id.indexOf(suffix, id.length - suffix.length) !== -1)
		{
			id = id.substring(0,id.length-suffix.length);
		}
		setattr(id,'class','sky-table-row-hover');
		setattr(id+"_right",'class','sky-table-row-hover');
	}
};
var dragDataTransferData;//becuz broken html drag spec...
eventHandlers['.sky-table-row']['dragstart'] = function(ev)
{
	var a = this.id.split("x"); 
	var table = "x"+a[1]+"x"+a[2];
	//ev.originalEvent.dataTransfer.setData("text", "table-row,"+table+","+ev.target.id);
	//dragDataTransferData = ev.originalEvent.dataTransfer.getData("text");
	
	ev.originalEvent.dataTransfer.setData("text", "bogus data");//so dragging works in firefox.
	
	dragDataTransferData = "table-row,"+table+","+ev.target.id;
}

eventHandlers['.sky-table-row']['dragover'] = function(ev)
{
	if (ev.target instanceof HTMLInputElement)
	{
		ev.preventDefault();
	}
	//var data = ev.originalEvent.dataTransfer.getData("text").split(",");
	var data = dragDataTransferData.split(",");
	if (data[0] != 'table-row')return;
	
	var a = this.id.split("x"); 
	var table = "x"+a[1]+"x"+a[2];
	if (data[1] != table) return;	
	
	$(this).addClass("sky-table-row_drag-over");
	var id = $(this).attr("id");
	//if (id.endsWith("_right"))
	if (strEndsWith(id,"_right"))
	{
		id = id.substring(0,id.length-6); 
	}
	else
	{
		id = id + "_right";
	}
	$('#'+id).addClass("sky-table-row_drag-over");
	
	
	ev.preventDefault();
}

eventHandlers['.sky-table-row']['dragleave'] = function(event)
{
	$(this).removeClass("sky-table-row_drag-over");
	var id = $(this).attr("id");
	//if (id.endsWith("_right"))
	if (strEndsWith(id,"_right"))
	{
		id = id.substring(0,id.length-6); 
	}
	else
	{
		id = id + "_right";
	}
	$('#'+id).removeClass("sky-table-row_drag-over");
}

eventHandlers['.sky-table-row']['drop'] = function(ev)
{
	//var data = ev.originalEvent.dataTransfer.getData("text").split(",");
	var data = dragDataTransferData.split(",");
	if (data[0] != 'table-row')return;
	
	var a = this.id.split("x"); 
	var table = "x"+a[1]+"x"+a[2];
	if (data[1] != table) return;	
	
	var a = data[2];
	var b = this.id;
	
	//if (a.endsWith("_right"))
	if (strEndsWith(a,"_right")) a = a.substring(0,a.length-6);
	//if (b.endsWith("_right"))
	if (strEndsWith(b,"_right")) b = b.substring(0,b.length-6);
	
    var ajaxurl = 'skylin/Table.php',
    data =  {'dragRow': a+","+b};
    $.post(ajaxurl, data,response);
}

eventHandlers['.sky-table-row_selected'] = {};
eventHandlers['.sky-table-row_selected']['dragstart'] = eventHandlers['.sky-table-row']['dragstart'];
eventHandlers['.sky-table-row_selected']['dragover'] = eventHandlers['.sky-table-row']['dragover'];
eventHandlers['.sky-table-row_selected']['dragleave'] = eventHandlers['.sky-table-row']['dragleave'];
eventHandlers['.sky-table-row_selected']['drop'] = eventHandlers['.sky-table-row']['drop'];
eventHandlers['.sky-table-row-hover']['dragstart'] = eventHandlers['.sky-table-row']['dragstart'];
eventHandlers['.sky-table-row-hover']['dragover'] = eventHandlers['.sky-table-row']['dragover'];
eventHandlers['.sky-table-row-hover']['dragleave'] = eventHandlers['.sky-table-row']['dragleave'];
eventHandlers['.sky-table-row-hover']['drop'] = eventHandlers['.sky-table-row']['drop'];

eventHandlers['.sky-page_control_item'] = {};
eventHandlers['.sky-page_control_item']['dragover'] = function(ev)
{
	if (ev.target instanceof HTMLInputElement)
	{
		ev.preventDefault();
	}
	var data = dragDataTransferData.split(",");
	if (data[0] != 'table-row')return;
	
	var a = this.id.split("x"); 
	var table = "x"+a[1]+"x"+a[2];
	if (data[1] != table) return;	
	
	$(this).addClass("sky-table-row_drag-over");
	
	
	ev.preventDefault();
}
eventHandlers['.sky-page_control_item']['dragleave'] = function(event)
{
	$(this).removeClass("sky-table-row_drag-over");
}
eventHandlers['.sky-page_control_item']['drop'] = function(ev)
{
	var data = dragDataTransferData.split(",");
	if (data[0] != 'table-row')return;
	
	var a = this.id.split("x"); 
	var table = "x"+a[1]+"x"+a[2];
	if (data[1] != table) return;	
	
	var b = a[4].substring(4);
	var a = data[2];

	
	if (strEndsWith(a,"_right")) a = a.substring(0,a.length-6);
	
	
    var ajaxurl = 'skylin/Table.php',
    data =  {'dragRowToPage': a+","+b};
    $.post(ajaxurl, data,response);
}

eventHandlers['.sky-table-row_toggle'] = {};
eventHandlers['.sky-table-row_toggle']['click'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).attr("id");
	id = id.substring(0,id.length-7);
	data =  {'toggleRow': id};
	$.post(ajaxurl, data,response);
};

eventHandlers['.sky-heading-sort-asc'] = {};
eventHandlers['.sky-heading-sort-asc']['mousedown'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).parent().parent().attr("id");
	console.log(id);
	data =  {'sortCol': id,
			'dir':'asc'};
	$.post(ajaxurl, data,response);
	event.preventDefault();
};

eventHandlers['.sky-heading-sort-desc'] = {};
eventHandlers['.sky-heading-sort-desc']['mousedown'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).parent().parent().attr("id");
	console.log(id);
	data =  {'sortCol': id,
			'dir':'desc'};
	$.post(ajaxurl, data,response);
	event.preventDefault();
};

eventHandlers['.sky-heading-sort-asc-selected'] = {};
eventHandlers['.sky-heading-sort-asc-selected']['mousedown'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).parent().parent().attr("id");
	console.log(id);
	data =  {'sortCol': id,
			'dir':'nosort'};
	$.post(ajaxurl, data,response);
	event.preventDefault();
};
eventHandlers['.sky-heading-sort-desc-selected'] = {};
eventHandlers['.sky-heading-sort-desc-selected']['mousedown'] = eventHandlers['.sky-heading-sort-asc-selected']['mousedown'];

eventHandlers['.sky-heading-col'] = {};
eventHandlers['.sky-heading-col']['mousedown'] = function(event)
{
	var ajaxurl = 'skylin/Table.php';
	id = $(this).attr("id");
	data =  {'selectCol': id};
	$.post(ajaxurl, data,response);
};


eventHandlers['.sky-heading-col']['dragstart'] = function(ev)
{
	var table = "todo";
	dragDataTransferData = "table-col,"+table+","+this.id;
}
eventHandlers['.sky-heading-col']['dragover'] = function(ev)
{
	if (ev.target instanceof HTMLInputElement)
	{
		ev.preventDefault();
	}
	//var data = ev.originalEvent.dataTransfer.getData("text").split(",");
	var data = dragDataTransferData.split(",");
	if (data[0] != 'table-col')return;
	
	var table = 'todo';
	if (data[1] != table) return;	
	
	$(this).addClass("sky-table-row_drag-over");
	
	ev.preventDefault();
}

eventHandlers['.sky-heading-col']['dragleave'] = function(ev)
{
	$(this).removeClass("sky-table-row_drag-over");
}

eventHandlers['.sky-heading-col']['drop'] = function(ev)
{
	$(this).removeClass("sky-table-row_drag-over");
	
	var data = dragDataTransferData.split(",");
	
    var ajaxurl = 'skylin/Table.php',
    data =  {'dragCol': data[2]+","+this.id};
    $.post(ajaxurl, data,response);
}

eventHandlers['.sky-grid_next_button'] = {};
eventHandlers['.sky-grid_next_button']['click'] = function()
{
	$("body").addClass("sky-wait");
    var id = $(this).attr("id");
    var ajaxurl = 'skylin/Table.php',
    data =  {'next': id};
    $.post(ajaxurl, data,responseAndResizeTable(id.substr(0,id.length-5)));
    //resizeTable($('#'+id.substr(0,id.length-5)));
	//setTimeout(function(){resizeTable($('#'+id.substr(0,id.length-5))); }, 5000);
};	
eventHandlers['.sky-grid_back_button'] = {};
eventHandlers['.sky-grid_back_button']['click'] = function()
{
	$("body").addClass("sky-wait");
    var id = $(this).attr("id");
    var ajaxurl = 'skylin/Table.php',
    data =  {'back': id};
    $.post(ajaxurl, data,responseAndResizeTable(id.substr(0,id.length-5)));
    //resizeTable($('#'+id.substr(0,id.length-5)));
	//setTimeout(function(){resizeTable($('#'+id.substr(0,id.length-5))); }, 5000);
};	

eventHandlers['.sky-table_frozen'] = {};
eventHandlers['.sky-table_frozen']['resize'] = function(event)
{
	/*
	console.log("resizing");
	var width = $(this).width();
	var totalwidth = $(this).attr("totalwidth");
	var leftwidth = $(this).attr("leftwidth");
	totalwidth = Math.min(width,totalwidth);
	var newRightwidth = totalwidth-leftwidth;
	$(this).find(".sky-table_frozen_row").css({"width":newRightwidth});
	*/
}

/** The parts of the frozen table whose rows area col is, when that table has a scrollbar; otherwise null. */
function frozenPartsOfCol(col)
{
	var table = $(col).closest('.sky-table_frozen')[0];
	var parts = table == null ? null : frozenParts(table);
	if (parts == null || parts.bar == null || (col !== parts.left && col !== parts.rightCol))
	{
		return null;
	}
	return parts;
}

eventHandlers['.sky-table_frozen_vscroll'] = {};
eventHandlers['.sky-table_frozen_vscroll']['scroll'] = function(event)
{
	var parts = frozenParts($(this).closest('.sky-table_frozen')[0]);
	if (parts != null)
	{
		syncFrozenRows(parts, this.scrollTop);
	}
}

eventHandlers['.sky-table-col'] = {};
// the browser scrolled a half itself (focus moved to a row out of view): the scrollbar, and so the other half, follow
eventHandlers['.sky-table-col']['scroll'] = function(event)
{
	var parts = frozenPartsOfCol(this);
	if (parts == null || parts.bar.scrollTop == this.scrollTop)
	{
		return;
	}
	// a half with less to scroll than the scrollbar stops early; it does not hold the other half back
	if (this.scrollTop < parts.bar.scrollTop && this.scrollTop + this.clientHeight >= this.scrollHeight - 1)
	{
		return;
	}
	parts.bar.scrollTop = this.scrollTop;
}
// the wheel over either half scrolls the rows; sideways (shift, a trackpad swipe) stays with the browser
eventHandlers['.sky-table-col']['wheel'] = function(event)
{
	var e = event.originalEvent;
	if (e.shiftKey || e.ctrlKey || Math.abs(e.deltaX) > Math.abs(e.deltaY))
	{
		return;
	}
	var parts = frozenPartsOfCol(this);
	if (parts == null)
	{
		return;
	}
	var before = parts.bar.scrollTop;
	parts.bar.scrollTop = before + e.deltaY * (e.deltaMode == 1 ? 16 : (e.deltaMode == 2 ? parts.bar.clientHeight : 1));
	if (parts.bar.scrollTop != before)
	{
		event.preventDefault();
	}
}

/**
 * True when the field clips its text: part of it is hidden or replaced by the ellipsis. A field that does not clip
 * (overflow visible) shows all of its text. Both widths are fractional (scrollWidth is rounded, so an auto-width field
 * as wide as its text could look cut off by a pixel), and the half pixel absorbs layout rounding.
 */
function isTextCutOff(el)
{
	var style = window.getComputedStyle(el);
	if (style.overflowX === 'visible')
	{
		return false;
	}
	var range = document.createRange();
	range.selectNodeContents(el);
	var text = range.getBoundingClientRect().width;
	var box = el.getBoundingClientRect().width - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight)
		- parseFloat(style.borderLeftWidth) - parseFloat(style.borderRightWidth);
	return text > box + 0.5;
}

eventHandlers['.sky-RoTextField'] = {};
eventHandlers['.sky-RoTextField']['mouseover'] = function(event)
{
	if (isTextCutOff(this))
	{
		hoverInfoWidth = $(this).width();
		hoverInfoHeight = $(this).height();
		$('#hover_info').html($(this).html());
		$('#hover_info').show();
		positionHoverInfo(event);
	}
};
eventHandlers['.sky-RoTextField']['mouseleave'] = function(event)
{
	//alert(2);
	$('#hover_info').html('');
	$('#hover_info').hide();
}
eventHandlers['.sky-tab'] = {};
eventHandlers['.sky-tab']['click'] = function(event)
{
    var ajaxurl = 'skylin/TabStrip.php',
    data =  {'changetab': $(this).attr("id")};
    $.post(ajaxurl, data,response);
    resizeTables($(this).parent());
    
    //This is a hack to work around an issue in chrome regarding iframes and scrollbars
	var $d = $(this).parent().children().last();
    //A tab that is not rendered yet, or has shallow content, has no element three levels down.
    var inner = $d.children().first().children().first().children().first()[0];
    if (inner && inner.tagName == 'IFRAME')
    {
    	$d[0].style.zoom = 1.03;
    	setTimeout(function(){$d[0].style.zoom = 1; }, 50);
    }
};
eventHandlers['.sky-image'] = {};
eventHandlers['.sky-image']['load'] = function(event)
{
    $("#"+$(this).attr("id")+"_l").hide();
	$(this).show();
};
eventHandlers['.sky-image']['error'] = function(event)
{
    $("#"+$(this).attr("id")+"_l").hide();
	$(this).show();
};
eventHandlers['.sky-image']['click'] = function()
{
	if ($(this).attr("action_name") !== 'undefined')
	{
		if ($('[block_action="'+$(this).attr("action_name")+'"]').length > 0)
		{
			return;
		}
	}
	$("body").addClass("sky-wait");
	$(this).attr("disabled",true);
    var ajaxurl = 'skylin/Image.php',
    data =  {'imageClick': $(this).attr("id")};
	$.post(ajaxurl, data,responseAndEnable($(this).attr("id")));
};	

eventHandlers['.sky-splitter_bar'] = {};
eventHandlers['.sky-splitter_bar']['mousedown'] = function(event)
{
	var id = $(this).attr("id").substr(0,$(this).attr("id").length-4);
	$("#"+id).toggleClass('sky-splitter_closed');
	$("#"+id+"_left").toggleClass('sky-splitter_left_closed');
    $("#"+id+"_right").toggleClass('sky-splitter_right_closed');
	$("#"+id+"_bar").toggleClass('sky-splitter_bar_closed');
	$("#"+id+"_button").toggleClass('sky-splitter_button_closed');
	
	resizeTables($("#"+id));

	var ajaxurl = 'skylin/Splitter.php';
	data =  {'toggle': $(this).attr("id")};
	$.post(ajaxurl, data,response);
	
};

eventHandlers['.sky-splitter_bar_reverse'] = {};
eventHandlers['.sky-splitter_bar_reverse']['mousedown'] = function(event)
{
	var id = $(this).attr("id").substr(0,$(this).attr("id").length-4);
	$("#"+id).toggleClass('sky-splitter_closed_reverse');
    $("#"+id+"_left").toggleClass('sky-splitter_left_closed_reverse');
	$("#"+id+"_right").toggleClass('sky-splitter_right_closed_reverse');
	$("#"+id+"_bar").toggleClass('sky-splitter_bar_closed_reverse');
	$("#"+id+"_button_reverse").toggleClass('sky-splitter_button_closed_reverse');

	resizeTables($("#"+id));
	
	var ajaxurl = 'skylin/Splitter.php';
	data =  {'toggle': $(this).attr("id")};
	$.post(ajaxurl, data,response);
	
};

eventHandlers['.sky-splitter_bar_reverse300'] = eventHandlers['.sky-splitter_bar_reverse'];


eventHandlers['.sky-tab_close'] = {};
eventHandlers['.sky-tab_close']['click'] = function(event)
{
	// Same choice as TabStrip::removeTabBySeq: the tab to the right, or to the left when closing the last one.
	// The server response removes the tab and checks the same radio.
	var tab = $(this).closest('li');
	if (tab.children('input.sky-tab').prop('checked'))
	{
		var next = tab.nextAll('li').first();
		if (next.length == 0)
		{
			next = tab.prevAll('li').first();
		}
		if (next.length > 0)
		{
			next.children('input.sky-tab').prop('checked', true);
			resizeTables(next);
		}
	}
	tab.hide();
	var ajaxurl = 'skylin/TabStrip.php';
	var data = {'close': $(this).attr("id")};
	$.post(ajaxurl, data, response);
};

eventHandlers['.sky-search_lov_table-row'] = {};
eventHandlers['.sky-search_lov_table-row']['mousedown'] = function(event)
{
	var ajaxurl = 'skylin/SearchLov.php';
	data =  {'selectLovRow': $(this).attr("id")};
	$.post(ajaxurl, data,response);
	
};	

eventHandlers['.sky-searchLovFilter'] = {};
eventHandlers['.sky-searchLovFilter']['keyup'] = function(event)
{
	var lovTable = $(this).parent().parent().parent().parent().find('.sky-search_lov_container');
	//alert(lovTable.attr('cols') + '   ' + $(this).attr('filter'));
	var cols = lovTable.attr('cols').split(',');
	var colValues = new Array(cols.length);
	var filters = $(this).parent().parent().parent().find('.sky-searchLovFilter');
	filters.each(function(index,value)
	{
		//alert( index + ": " + value.getAttribute("filter") + ": " +value.value);
		var filterName = value.getAttribute("filter");
		var filterValue = value.value;
		inner:
		for (var i = 0; i < cols.length;i++)
		{
			if (cols[i] == filterName)
			{
				if ((filterValue+'').length > 0)
				{
					colValues[i] = filterValue;
				}
				break inner;
			}
		}
	});
	
	var rows = lovTable.find('*');
	rows.each(function(rowIndex,rowValue)
	{
		var vis = true;
		$(rowValue).find('.sky-search_lov_col').each(function(colIndex,colValue)
		{
			//alert(rowIndex+":"+colIndex+":"+$(colValue).html());
			if (colValues[colIndex] !== undefined)
			{
				var a = $(colValue).html().toUpperCase();
				var b = colValues[colIndex].toUpperCase();
				if ((a.indexOf(b) <= -1 && b.indexOf(a) <= -1) || (a.length == 0 && b.length > 0))
				{
					vis = false;
				}
			}
		});
		if (vis)
		{
			$(rowValue).show();
		}
		else
		{
			$(rowValue).hide();
		}
	});
};	

eventHandlers['.sky-search_lov_close'] = {};
eventHandlers['.sky-search_lov_close']['click'] = function(event)
{
	$(this).parent().parent().parent().html("");
};

eventHandlers['.sky-anchor_panel_close'] = {};
eventHandlers['.sky-anchor_panel_close']['click'] = function(event)
{
	$(this).parent().html("");
};

eventHandlers['.sky-choiceLov'] = {};
eventHandlers['.sky-choiceLov']['change'] = function(event)
{
	$(this).find('.sky-blank').remove();
	$(this).parent().prop('class','sky-TextField_tip_disabled');
	var ajaxurl = 'skylin/ChoiceLov.php';
	data =  {'selectChoiceLovRow': $(this).val()};
	$.post(ajaxurl, data,response);
};

eventHandlers['.sky-check'] = {};
eventHandlers['.sky-check']['click'] = function(event)
{
	var ajaxurl = 'skylin/Checkbox.php';
	data =  {'checkBoxClick': $(this).attr("id")};
	$.post(ajaxurl, data,response);
};

eventHandlers['.sky-file_upload'] = {};
eventHandlers['.sky-file_upload']['change'] = function(event)
{
	//alert(event.target.files[0].name);
	var ajaxurl = 'skylin/File.php';
	var data = new FormData();
	data.append('FILE_UPLOAD_FILE', event.target.files[0]);
	data.append('FILE_UPLOAD',$(this).parent().attr("id"));
	$.ajax({url: ajaxurl,
		   data: data,
		   cache: false,
		   contentType: false,
		   processData: false,
		   type: 'POST',
		   success: response});
}
eventHandlers['.sky-file_upload_trigger'] = {};
eventHandlers['.sky-file_upload_trigger']['click'] = function(event)
{
	$(this).parent().children().first().trigger('click');
}

eventHandlers['.sky-file_download'] = {};
eventHandlers['.sky-file_download']['click'] = function(event)
{
	var parent = $(this).parent();
	var ajaxurl = 'skylin/File.php';
	data =  {'FILE_DOWNLOAD': $(this).parent().attr("id")};
	$.post(ajaxurl, data,function(data,status){response(data,status);download(parent.attr("urltodownload"));});

}

eventHandlers['.sky-file_area'] = {};
eventHandlers['.sky-file_area']['dragover'] = function(event)
{
	event.preventDefault();//without this the browser opens the dropped file instead of firing drop
	event.originalEvent.dataTransfer.dropEffect = this.getAttribute('uploadtoken') ? 'copy' : 'none';
}
eventHandlers['.sky-file_area']['drop'] = function(event)
{
	event.preventDefault();
	var area = this;
	if (!area.getAttribute('uploadtoken'))
	{
		return;//not editable: the server gave this area no token
	}
	var entries = [];
	var items = event.originalEvent.dataTransfer.items;
	for (var i = 0; i < items.length; i++)
	{
		var entry = items[i].kind == 'file' ? items[i].webkitGetAsEntry() : null;
		if (entry)
		{
			entries.push(entry);
		}
	}
	Promise.all(entries.map(fileAreaFiles)).then(function(lists)
	{
		var files = lists.flat();
		if (files.length == 0)
		{
			return;
		}
		var labels = files.map(function(file)
		{
			if (!area.classList.contains('sky-file_area_standalone'))
			{
				return null;
			}
			var label = document.createElement('div');
			label.textContent = file.name;
			area.appendChild(label);
			return label;
		});
		var worker = new Worker('skylin/file-upload-worker.js');
		worker.onmessage = function(msg)
		{
			if (msg.data.type == 'uploaded')
			{
				if (msg.data.ok && labels[msg.data.index] != null)
				{
					labels[msg.data.index].classList.add('sky-file_area_uploaded_text');
				}
			}
			else if (msg.data.type == 'done')
			{
				worker.terminate();
				$.post('skylin/FileArea.php', {'FILE_AREA_UPLOAD': area.id}, response);
			}
		};
		worker.postMessage({url: new URL('restless.php?com.distantmelody.framework.skylin.services.builtin.FileUpload', document.baseURI).href,
							header: area.getAttribute('viewid')+'_'+area.getAttribute('uploadtoken')+'_',
							files: files});
	});
}

//the files of a dropped entry: the file itself, or every file under a directory
function fileAreaFiles(entry)
{
	return new Promise(function(resolve)
	{
		if (entry.isFile)
		{
			entry.file(function(file){resolve([file]);}, function(){resolve([]);});
			return;
		}
		if (!entry.isDirectory)
		{
			resolve([]);
			return;
		}
		var reader = entry.createReader();
		var children = [];
		function readMore()//readEntries answers in batches, and an empty batch at the end
		{
			reader.readEntries(function(batch)
			{
				if (batch.length == 0)
				{
					Promise.all(children.map(fileAreaFiles)).then(function(lists){resolve(lists.flat());});
					return;
				}
				children.push.apply(children, batch);
				readMore();
			}, function(){resolve([]);});
		}
		readMore();
	});
}


function templateEvent(name,id,data = null)
{
    var ajaxurl = 'skylin/Template.php',
    data =  {'templateEvent': id,
    		 'eventName':name,
    		 "eventData":data==null?null:JSON.stringify(data)};
    $.post(ajaxurl, data,response);
}



