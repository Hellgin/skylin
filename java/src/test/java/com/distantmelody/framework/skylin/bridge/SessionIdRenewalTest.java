package com.distantmelody.framework.skylin.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.distantmelody.framework.skylin.server.Server;
import com.distantmelody.framework.skylin.websocket.SocketServer;

/**
 * BridgeSession.renewId: the session and its file move to a new id, the old id is unknown, and every WebSocket opened
 * with the old id is dropped without a reload. For 30 seconds the old id is known as renewed: PHP refuses a request
 * with it without a new session, and a reconnect with it is closed without a reload.
 */
class SessionIdRenewalTest
{
	private static final String OLD = "renewtest-0123456789abcdef0123";

	@TempDir
	Path tmp;
	private BridgeSessionHandler handler;
	private final Map<String, BridgeSession> others = new HashMap<String, BridgeSession>();

	@BeforeEach
	void startWithoutSessionsAndWithATemporarySavePath()
	{
		others.putAll(BridgeSession.sessions);
		BridgeSession.sessions.clear();
		SessionExpiry.renewedIds.clear();
		handler = Server.bridgeSessionHandler;
		Server.bridgeSessionHandler = new BridgeSessionHandler();
		Server.bridgeSessionHandler.savepath = tmp.toString();
	}

	@AfterEach
	void restore()
	{
		SessionExpiry.renewedIds.clear();
		BridgeSession.sessions.clear();
		BridgeSession.sessions.putAll(others);
		Server.bridgeSessionHandler = handler;
	}

	private BridgeSession session() throws Exception
	{
		BridgeSession session = new BridgeSession(OLD, null);
		BridgeSession.sessions.put(OLD, session);
		Files.writeString(tmp.resolve("sess1_" + OLD), "data");
		return session;
	}

	@Test
	void theSessionAndItsFileMoveToANewId() throws Exception
	{
		BridgeSession session = session();
		session.renewId();

		String id = SessionExpiry.renewId(session);

		assertTrue(id != null && id.matches("[0-9a-f]{32}"), "32 hex digits, as PHP makes them: " + id);
		assertEquals(id, session.getId());
		assertSame(session, BridgeSession.sessions.get(id));
		assertFalse(BridgeSession.sessions.containsKey(OLD), "the old id is unknown");
		assertEquals("data", Files.readString(tmp.resolve("sess1_" + id)));
		assertFalse(Files.exists(tmp.resolve("sess1_" + OLD)));
		assertFalse(session.isLocked(), "the lock is released");
		assertNull(SessionExpiry.renewId(session), "once: a new id was asked for one request");
		assertEquals(id, session.getId());
		assertTrue(SessionExpiry.isRenewedId(OLD), "the old id is known as renewed");
		assertFalse(SessionExpiry.isRenewedId(id), "the new one is not");
	}

	@Test
	void theOldIdIsKnownAsRenewedFor30Seconds() throws Exception
	{
		BridgeSession session = session();
		session.renewId();
		SessionExpiry.renewId(session);
		long at = SessionExpiry.renewedIds.get(OLD).longValue();

		assertTrue(SessionExpiry.isRenewedId(OLD, at + 29_999));
		assertFalse(SessionExpiry.isRenewedId(OLD, at + 30_000));
		assertFalse(SessionExpiry.isRenewedId("never-renewed-0123456789abcdef", at));
		assertFalse(SessionExpiry.isRenewedId(null, at));

		SessionExpiry.sweep(at + 29_999, 3_600_000);
		assertTrue(SessionExpiry.renewedIds.containsKey(OLD), "the sweep keeps it within the 30 seconds");
		SessionExpiry.sweep(at + 30_000, 3_600_000);
		assertFalse(SessionExpiry.renewedIds.containsKey(OLD), "and drops it after them");
		assertSame(session, BridgeSession.sessions.get(session.getId()), "the session itself stays");
	}

	@Test
	void theSessionHandlerTellsPhpThatAnIdWasRenewed() throws Exception
	{
		BridgeSession session = session();
		assertEquals("false", renewed(OLD), "a live id");
		session.renewId();
		String id = SessionExpiry.renewId(session);

		assertEquals("true", renewed(OLD));
		assertEquals("false", renewed(id), "the new id");
		assertEquals("false", renewed("../../renewtest-0123456789abcdef"), "an id that is not valid");
		SessionExpiry.renewedIds.put(OLD, Long.valueOf(System.currentTimeMillis() - SessionExpiry.RENEWED_ID_MILLIS));
		assertEquals("false", renewed(OLD), "after 30 seconds");
	}

	private static String renewed(String id)
	{
		byte[] data = ("8," + id).getBytes(StandardCharsets.UTF_8);
		return new String(Server.bridgeSessionHandler.process(new ByteReader(data)), StandardCharsets.UTF_8);
	}

	@Test
	void nothingMovesWithoutRenewIdOrForAnEndedSession() throws Exception
	{
		BridgeSession session = session();
		assertNull(SessionExpiry.renewId(session));
		assertSame(session, BridgeSession.sessions.get(OLD));
		assertTrue(Files.exists(tmp.resolve("sess1_" + OLD)));

		session.renewId();
		session.destroy();
		assertNull(SessionExpiry.renewId(session), "an ended session gets no id");
		assertTrue(BridgeSession.sessions.isEmpty());
	}

	@Test
	void thePagesWebSocketsAreDroppedWithoutAReloadAndReconnectWithTheNewId() throws Exception
	{
		BridgeSession session = session();
		SocketServer server = server();
		try
		{
			Client page = connect(server, OLD);
			page.send("CONNECTED,1");
			waitUntil(() -> session.getSessionSockets(1).size() == 1);

			session.renewId();
			String id = SessionExpiry.renewId(session);
			waitUntil(page::isClosed);

			assertTrue(page.isClosed(), "the connection opened with the old id is closed");
			assertEquals(List.of(), page.received, "without telling the page to reload");
			assertEquals(0, session.getSessionSockets(1).size());

			Client again = connect(server, id);
			again.send("CONNECTED,1");
			waitUntil(() -> session.getSessionSockets(1).size() == 1);
			assertEquals(1, session.getSessionSockets(1).size(), "the page reconnects with its new cookie");

			Client early = new Client(new URI("ws://127.0.0.1:" + server.getPort() + "/SessionSocket"), OLD);
			early.connect();
			waitUntil(early::isClosed);
			assertTrue(early.isClosed(), "a reconnect before the new cookie arrived is closed");
			assertEquals(List.of(), early.received, "without telling the page to reload, while the old id is known as renewed");

			SessionExpiry.renewedIds.put(OLD, Long.valueOf(System.currentTimeMillis() - SessionExpiry.RENEWED_ID_MILLIS));
			Client old = new Client(new URI("ws://127.0.0.1:" + server.getPort() + "/SessionSocket"), OLD);
			old.connect();
			waitUntil(() -> !old.received.isEmpty());
			assertEquals(List.of("FORCE_REFRESH"), old.received, "after 30 seconds the old id is unknown");
			again.closeBlocking();
		}
		finally
		{
			server.stop(1000);
		}
	}

	@Test
	void aConnectionOpenedWithTheOldIdIsClosedAtItsNextMessage() throws Exception
	{
		BridgeSession session = session();
		SocketServer server = server();
		try
		{
			//not registered yet, so the renewal does not close them
			Client registering = connect(server, OLD);
			Client sending = connect(server, OLD);

			session.renewId();
			SessionExpiry.renewId(session);
			session.lastPing = 0;
			session.lastActivity = 0;
			registering.send("CONNECTED,1");
			sending.send("AM,1-2,{}");
			waitUntil(() -> registering.isClosed() && sending.isClosed());

			assertTrue(registering.isClosed() && sending.isClosed());
			assertEquals(List.of(), registering.received, "closed without a word");
			assertEquals(List.of(), sending.received, "closed without a word");
			assertEquals(0, session.getSessionSockets(1).size(), "it never joins the session");
			assertEquals(0, session.lastPing);
			assertEquals(0, session.lastActivity, "and nothing it sent reached the session");
		}
		finally
		{
			server.stop(1000);
		}
	}

	@Test
	void aPageOfAnEndedSessionIsStillToldToReload() throws Exception
	{
		BridgeSession session = session();
		SocketServer server = server();
		try
		{
			Client page = connect(server, OLD);
			session.destroy();
			page.send("PING,1");
			waitUntil(() -> !page.received.isEmpty());

			assertEquals(List.of("FORCE_REFRESH"), page.received);
		}
		finally
		{
			server.stop(1000);
		}
	}

	private static SocketServer server() throws Exception
	{
		SocketServer server = new SocketServer(0, 1);
		server.start();
		waitUntil(() -> server.getPort() > 0);
		return server;
	}

	private static Client connect(SocketServer server, String sessionId) throws Exception
	{
		Client client = new Client(new URI("ws://127.0.0.1:" + server.getPort() + "/SessionSocket"), sessionId);
		assertTrue(client.connectBlocking(5, TimeUnit.SECONDS));
		return client;
	}

	private static void waitUntil(Check check) throws Exception
	{
		long deadline = System.currentTimeMillis() + 5000;
		while (!check.ready() && System.currentTimeMillis() < deadline)
		{
			Thread.sleep(20);
		}
	}

	private interface Check
	{
		boolean ready() throws Exception;
	}

	private static class Client extends WebSocketClient
	{
		final List<String> received = new CopyOnWriteArrayList<String>();

		Client(URI serverUri, String sessionId)
		{
			super(serverUri, Map.of("Cookie", "PHPSESSID=" + sessionId, "Origin", "http://127.0.0.1"));
		}

		public void onOpen(ServerHandshake handshake)
		{
		}

		public void onMessage(String message)
		{
			received.add(message);
		}

		public void onMessage(ByteBuffer bytes)
		{
		}

		public void onClose(int code, String reason, boolean remote)
		{
		}

		public void onError(Exception ex)
		{
		}
	}
}
