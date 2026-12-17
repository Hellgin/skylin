package com.distantmelody.framework.skylin.websocket;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

import org.java_websocket.WebSocket;
import org.java_websocket.drafts.Draft;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.exceptions.InvalidDataException;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.java_websocket.extensions.IExtension;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.handshake.ServerHandshakeBuilder;
import org.java_websocket.server.WebSocketServer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.distantmelody.framework.skylin.TemplateChannel;
import com.distantmelody.framework.skylin.bridge.BridgeSession;
import com.distantmelody.framework.skylin.bridge.SessionExpiry;
import com.distantmelody.framework.skylin.util.Util;
import com.distantmelody.library.json.J;

public class SocketServer extends WebSocketServer{

	private static final Logger LOG = LoggerFactory.getLogger(SocketServer.class);

	/** The largest message a browser may send, in bytes, unless FrameworkParams sets WEB_SOCKET_MAX_MESSAGE_SIZE. */
	public static final int DEFAULT_MAX_MESSAGE_SIZE = 1024 * 1024;
	
	ConcurrentHashMap<WebSocket,SessionSocket> sockets = new ConcurrentHashMap<WebSocket,SessionSocket>();

	public SocketServer( int port,int decoders ) throws UnknownHostException {
		this(port, decoders, maxMessageSize(Util.getFrameworkParam("WEB_SOCKET_MAX_MESSAGE_SIZE")));
	}

	/**
	 * A frame, or a message sent in several frames, over maxMessageSize bytes closes that connection (1009). Without a
	 * limit the library reserves whatever size a frame header claims, so one header claiming 2 GB stopped the server.
	 */
	SocketServer(int port, int decoders, int maxMessageSize) {
		super(new InetSocketAddress(port), decoders,
			Collections.<Draft>singletonList(new Draft_6455(Collections.<IExtension>emptyList(), maxMessageSize)));
	}

	/** The WEB_SOCKET_MAX_MESSAGE_SIZE value in bytes; the default when it is not set or not a positive whole number. */
	static int maxMessageSize(String param) {
		if (param == null || param.isBlank()) return DEFAULT_MAX_MESSAGE_SIZE;
		try {
			int size = Integer.parseInt(param.trim());
			if (size > 0) return size;
		}
		catch (NumberFormatException e) {
		}
		LOG.warn("WEB_SOCKET_MAX_MESSAGE_SIZE '{}' is not a positive number of bytes; using {}", param, Integer.valueOf(DEFAULT_MAX_MESSAGE_SIZE));
		return DEFAULT_MAX_MESSAGE_SIZE;
	}
	
	/**
	 * Refuses a handshake that another origin's page sent, before the connection opens. The connection acts on the
	 * session cookie alone, and SameSite=Lax does not keep that cookie from a page on a sibling subdomain (the same site).
	 * Each refusal is logged with the header values; the browser's page tries again a second later.
	 */
	@Override
	public ServerHandshakeBuilder onWebsocketHandshakeReceivedAsServer(WebSocket conn, Draft draft, ClientHandshake request)
		throws InvalidDataException {
		ServerHandshakeBuilder response = super.onWebsocketHandshakeReceivedAsServer(conn, draft, request);
		String site = request.getFieldValue("Sec-Fetch-Site");
		String origin = request.getFieldValue("Origin");
		String host = request.getFieldValue("Host");
		String forwardedHost = request.getFieldValue("X-Forwarded-Host");
		if (!fromThisOrigin(site, origin, host, forwardedHost)) {
			LOG.warn("Refused a WebSocket handshake from another origin: sec-fetch-site={}, origin={}, host={}, x-forwarded-host={}",
				cut(site, 50), cut(origin, 200), cut(host, 200), cut(forwardedHost, 200));
			throw new InvalidDataException(CloseFrame.POLICY_VALIDATION, "The handshake is not from a page of this origin");
		}
		return response;
	}

	/**
	 * Whether a handshake comes from a page of this origin, judged as RequestOrigin.php judges a POST. The browser's
	 * Sec-Fetch-Site decides: only same-origin passes. A browser without it is judged by Origin, whose host must be the
	 * host the browser connected to: Host, or an entry of X-Forwarded-Host, which a reverse proxy that replaces Host
	 * (Apache's ProxyPass) sets to the Host it received. Only host names count, case-insensitively: behind a TLS proxy
	 * the scheme differs. Unlike a POST, a handshake with neither header is refused: the WebSocket is only for pages.
	 * A page can set none of these headers.
	 */
	static boolean fromThisOrigin(String site, String origin, String host, String forwardedHost) {
		if (site != null && !site.isEmpty()) return "same-origin".equals(site);
		if (origin == null || origin.isEmpty()) return false;
		String originHost = hostOf(origin);
		if (originHost == null) return false;
		if (originHost.equalsIgnoreCase(hostOf("http://" + nullToEmpty(host).trim()))) return true;
		for (String forwarded : nullToEmpty(forwardedHost).split(",")) {
			if (originHost.equalsIgnoreCase(hostOf("http://" + forwarded.trim()))) return true;
		}
		return false;
	}

	/** The host name of a URL, or null when it has none. */
	private static String hostOf(String url) {
		try {
			String host = new URI(url.trim()).getHost();
			return host == null || host.isEmpty() ? null : host;
		}
		catch (URISyntaxException e) {
			return null;
		}
	}

	private static String nullToEmpty(String s) {
		return s == null ? "" : s;
	}

	private static String cut(String s, int max) {
		String value = nullToEmpty(s);
		return value.length() > max ? value.substring(0, max) : value;
	}

	/**
	 * Only a browser with a session this JVM holds may stay connected. Any other is told to reload, as before, and
	 * closed before it can send anything; after a JVM restart that reload gives the page a new session. A browser with
	 * an id its session just gave up (SessionExpiry.isRenewedId) is closed without a word instead: the response with the
	 * new cookie is still on its way, and the page tries again a second later. Once the id is no longer known as
	 * renewed, a page that never got the new cookie is told to reload.
	 * <p>
	 * The connection keeps the session of its handshake cookie, and that cookie's id, so the cookie can be HttpOnly and
	 * messages do not name a session. A handshake from another origin's page never gets here
	 * (onWebsocketHandshakeReceivedAsServer). Keep the cookie SameSite Lax or Strict all the same: that check relies on
	 * the browser's headers, and SameSite keeps the cookie off another site's handshake even without them.
	 */
    public void onOpen(WebSocket session, ClientHandshake handshake) {
		String id = sessionCookie(handshake.getFieldValue("Cookie"));
		BridgeSession bs = id == null ? null : BridgeSession.sessions.get(id);
		if (bs == null && SessionExpiry.isRenewedId(id))
		{
			session.close();
			return;
		}
		if (bs == null)
		{
			forceRefresh(session);
			return;
		}
		session.setAttachment(new Binding(bs, id));
    }

	/** The session a connection opened with, and the id its handshake cookie named. */
	private record Binding(BridgeSession session, String id) {}

	/**
	 * The session a message of the connection may use. Null, after telling the page to reload, when the session has
	 * ended; null, after closing the connection without a word, when the session has a new id since the handshake
	 * (BridgeSession.renewId): only the old id's holder can have sent it, and the page reconnects with its new cookie.
	 */
	private BridgeSession sessionOf(WebSocket websocketSession) {
		Binding binding = websocketSession.getAttachment();
		if (binding == null || BridgeSession.sessions.get(binding.session().getId()) != binding.session())
		{
			forceRefresh(websocketSession);
			return null;
		}
		if (!binding.id().equals(binding.session().getId()))
		{
			websocketSession.close();
			return null;
		}
		return binding.session();
	}

	/** The PHPSESSID value of a Cookie header, or null. */
	static String sessionCookie(String header) {
		if (header == null) return null;
		for (String cookie : header.split(";")) {
			String c = cookie.trim();
			if (c.startsWith("PHPSESSID=")) {
				String id = c.substring("PHPSESSID=".length());
				return BridgeSession.isValidId(id) ? id : null;
			}
		}
		return null;
	}

    public void onMessage(WebSocket websocketSession,ByteBuffer messageBuffer) {
    	//System.out.println("received bytes: " + new String(message.array()));
    	byte[] data = messageBuffer.array();
    	if (data.length == 0 || (data[0] & 0xFF) > data.length - 1)
    	{
    		LOG.warn("Dropped a binary message shorter than its header");
    		return;
    	}
    	int headerLength = data[0] & 0xFF;//a length of 128 and more is a negative byte
    	byte[] header = new byte[headerLength];
    	byte[] message = new byte[data.length-headerLength-1];
    	System.arraycopy(data, 1, header, 0, headerLength);
    	System.arraycopy(data, 1+headerLength, message, 0, message.length);
    	
    	/*
    	System.out.println("header " + new String(header, StandardCharsets.UTF_8));
    	for (int i = 0; i < message.length;i++)
    	{
    		System.out.println("message " +i+": " + message[i]);
    	}*/
    	
    	String[] m = new String(header, StandardCharsets.UTF_8).split(",", 2);
    	
   		BridgeSession bs = sessionOf(websocketSession);
		if (bs == null)
		{
			return;
		}
		bs.touch();
    	
		if ("AM".equals(m[0]) && m.length == 2)
		{
			TemplateChannel.Target target = target(websocketSession, bs, m[1]);
			if (target != null)
			{
				//the library logs a RuntimeException of a handler, but stops the whole server on a StackOverflowError
				try
				{
					target.receiveBinary(message);
				}
				catch (StackOverflowError e)
				{
					LOG.error("Template {} overflowed the stack handling a binary message", target.templateId(), e);
				}
			}
		}
    }

	/** The template a message's channel names; null when there is none, after telling the page to refresh if its AM is gone. */
	private TemplateChannel.Target target(WebSocket websocketSession, BridgeSession bs, String channel) {
		try {
			return TemplateChannel.resolve(bs, channel);
		}
		catch (TemplateChannel.UnresolvableChannel e) {
			if (e.failure == TemplateChannel.Failure.UNKNOWN_AM) {
				LOG.warn("A browser sent a message to an AM its session does not have; telling it to refresh");
				forceRefresh(websocketSession);
			}
			return null;
		}
	}

    public void onMessage(WebSocket websocketSession,String message) {
    		String[] m = message.split(",", 3);
    		
       		BridgeSession bs = sessionOf(websocketSession);
    		if (bs == null)
    		{
    			return;
    		}
    		//the framework sends CONNECTED and PING by itself, so a page left open must not keep its session with them (SessionExpiry)
    		if ("CONNECTED".equals(m[0]) || "PING".equals(m[0]))
    		{
    			bs.pinged();
    		}
    		else
    		{
    			bs.touch();
    		}
    		
    		if ("AM".equals(m[0]))
    		{
    			if (m.length != 3)
    			{
    				LOG.warn("Dropped an AM message without a channel and a message");
    				return;
    			}
    			TemplateChannel.Target target = target(websocketSession, bs, m[1]);
    			if (target == null)
    			{
    				return;
    			}
    			J in;
    			try
    			{
    				in = J.fromString(m[2]);
    			}
    			catch (RuntimeException e)
    			{
    				LOG.warn("Dropped a message for template {} that is not JSON ({})", target.templateId(), e.getClass().getSimpleName());
    				return;
    			}
    			//the library logs a RuntimeException of a handler, but stops the whole server on a StackOverflowError
    			try
    			{
    				target.receive(in);
    			}
    			catch (StackOverflowError e)
    			{
    				LOG.error("Template {} overflowed the stack handling a message", target.templateId(), e);
    			}
    		}
    		else if ("CONNECTED".equals(m[0]))
    		{
    			if (!sockets.containsKey(websocketSession))
    			{
	        		SessionSocket ss = new SessionSocket();
	        		ss.session = bs;
	            	//ss.session.setSessionSocket(ss);
	        		long appId = Long.parseLong(m[1]);
	        		ss.session.addSessionSocket(appId,ss);
	            	ss.websocketSession = websocketSession;
	            	ss.appId = appId;
	            	sockets.put(websocketSession, ss);
	        		//System.out.println("session id: " + ss.session.getId());
    			}
    		}
    		else if ("PING".equals(m[0]))
    		{
    			for (SessionSocket ss:bs.getSessionSockets(Long.parseLong(m[1])))
    			{
    				if (ss.websocketSession == websocketSession)
    				{
    					ss.pingReturned();
    				}
    			}
    		}
    }


    public void onClose(WebSocket session,int arg1, String arg2, boolean arg3) {
    	SessionSocket socket = sockets.remove(session);
    	if (socket != null)
    	{
    		socket.closed = true;
    		socket.detach();
    	}
    }


    public void onError(WebSocket session,Exception ex) {
    	ex.printStackTrace();
    }

	/** The browser is already gone, so telling it to refresh cannot succeed and is not a server error. */
	private void forceRefresh(WebSocket websocketSession)
	{
		try
		{
			websocketSession.send("FORCE_REFRESH");
			websocketSession.close();
		}
		catch (WebsocketNotConnectedException e)
		{
		}
	}
    
    public boolean isClosed()
    {
    	return true;
    }

	@Override
	public void onStart() {
	
	}

	public void closeAllConnections() {
		for (WebSocket s:sockets.keySet())
		{
			try{s.close();}catch (Exception e) {};
		}
	}
    



}