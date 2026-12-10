package com.distantmelody.framework.skylin.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;

import org.java_websocket.WebSocket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.distantmelody.framework.skylin.server.Server;
import com.distantmelody.framework.skylin.websocket.SessionSocket;

/** Unused sessions end with their file; SESSION_MAX evicts only sessions without an open page. */
class SessionExpiryTest
{
	private static final long TIMEOUT = 60 * 60_000L;

	@TempDir
	Path tmp;
	private BridgeSessionHandler handler;
	private final Map<String, BridgeSession> others = new HashMap<String, BridgeSession>();

	@BeforeEach
	void startWithoutSessionsAndWithATemporarySavePath()
	{
		others.putAll(BridgeSession.sessions);
		BridgeSession.sessions.clear();
		handler = Server.bridgeSessionHandler;
		Server.bridgeSessionHandler = new BridgeSessionHandler();
		Server.bridgeSessionHandler.savepath = tmp.toString();
	}

	@AfterEach
	void restore()
	{
		BridgeSession.sessions.clear();
		BridgeSession.sessions.putAll(others);
		Server.bridgeSessionHandler = handler;
		Server.frameworkParams.remove("SESSION_TIMEOUT_MINUTES");
		Server.frameworkParams.remove("SESSION_MAX");
	}

	private static String id(String name)
	{
		return "expirytest-" + name + "-0123456789abcdef";
	}

	private BridgeSession session(String name, long lastActivity) throws Exception
	{
		String id = id(name);
		BridgeSession session = new BridgeSession(id, null);
		session.lastActivity = lastActivity;
		BridgeSession.sessions.put(id, session);
		Files.writeString(file(name), "data");
		return session;
	}

	private Path file(String name)
	{
		return tmp.resolve("sess1_" + id(name));
	}

	private static void openPage(BridgeSession session)
	{
		SessionSocket socket = new SessionSocket();
		socket.websocketSession = (WebSocket) Proxy.newProxyInstance(SessionExpiryTest.class.getClassLoader(),
			new Class<?>[] {WebSocket.class}, (proxy, method, args) -> null);
		session.addSessionSocket(1, socket);
	}

	@Test
	void sessionUnusedForLongerThanTheTimeoutEndsWithItsFile() throws Exception
	{
		long now = System.currentTimeMillis();
		BridgeSession idle = session("idle", now - TIMEOUT - 1);
		openPage(idle);
		session("used", now - TIMEOUT);

		SessionExpiry.sweep(now, TIMEOUT);

		assertFalse(BridgeSession.sessions.containsKey(id("idle")));
		assertFalse(Files.exists(file("idle")));
		assertFalse(idle.hasOpenSocket(), "its pages are closed");
		assertTrue(BridgeSession.sessions.containsKey(id("used")));
		assertTrue(Files.exists(file("used")));
	}

	@Test
	void touchKeepsTheSession() throws Exception
	{
		long now = System.currentTimeMillis();
		BridgeSession session = session("touched", now - TIMEOUT - 1);
		session.touch();

		SessionExpiry.sweep(now, TIMEOUT);

		assertTrue(BridgeSession.sessions.containsKey(id("touched")));
	}

	@Test
	void pingsDoNotKeepAnOpenPageItsSession() throws Exception
	{
		long now = System.currentTimeMillis();
		BridgeSession session = session("pinged", now - TIMEOUT - 1);
		openPage(session);
		session.pinged();

		SessionExpiry.sweep(now, TIMEOUT);

		assertFalse(BridgeSession.sessions.containsKey(id("pinged")));
		assertFalse(session.hasOpenSocket(), "its pages are closed");
		assertTrue(session.lastPing >= now, "the ping is still recorded");
	}

	@Test
	void sessionThatARequestHoldsIsLeftForTheNextSweep() throws Exception
	{
		long now = System.currentTimeMillis();
		BridgeSession session = session("held", now - TIMEOUT - 1);
		session.getLock();

		SessionExpiry.sweep(now, TIMEOUT);
		assertTrue(BridgeSession.sessions.containsKey(id("held")));
		assertTrue(session.isLocked(), "the request keeps its lock");

		session.releaseLock();
		SessionExpiry.sweep(now, TIMEOUT);
		assertFalse(BridgeSession.sessions.containsKey(id("held")));
	}

	@Test
	void sessionFilesWithoutASessionAreDeletedAfterTheGracePeriod() throws Exception
	{
		long now = System.currentTimeMillis();
		Path old = file("orphan-old");
		Path recent = file("orphan-recent");
		Path other = tmp.resolve("not-a-session-file");
		for (Path p : new Path[] {old, recent, other})
		{
			Files.writeString(p, "data");
		}
		Files.setLastModifiedTime(old, FileTime.fromMillis(now - SessionExpiry.ORPHAN_FILE_GRACE_MILLIS - 1000));
		Files.setLastModifiedTime(other, FileTime.fromMillis(now - TIMEOUT));
		session("kept", now);
		Files.setLastModifiedTime(file("kept"), FileTime.fromMillis(now - TIMEOUT));

		SessionExpiry.sweep(now, TIMEOUT);

		assertFalse(Files.exists(old));
		assertTrue(Files.exists(recent), "a request may be about to bind it");
		assertTrue(Files.exists(other));
		assertTrue(Files.exists(file("kept")), "the file of a session the JVM holds stays, however old");
	}

	@Test
	void createReturnsTheSessionThatExistsAndMarksItUsed() throws Exception
	{
		long now = System.currentTimeMillis();
		BridgeSession session = session("existing", now - TIMEOUT);

		assertSame(session, SessionExpiry.create(id("existing"), null, now, TIMEOUT, 1));
		assertTrue(session.lastActivity >= now);
	}

	@Test
	void bindExistingNeverCreatesASession()
	{
		assertNull(SessionExpiry.bindExisting(id("unknown")));
		assertNull(SessionExpiry.bindExisting("../not-an-id"));
		assertFalse(BridgeSession.sessions.containsKey(id("unknown")));
	}

	@Test
	void atTheCapUnusedSessionsEndFirst() throws Exception
	{
		long now = System.currentTimeMillis();
		session("cap-idle", now - TIMEOUT - 1);
		session("cap-used", now - TIMEOUT + 1000);

		BridgeSession created = SessionExpiry.create(id("cap-new"), null, now, TIMEOUT, 2);

		assertSame(created, BridgeSession.sessions.get(id("cap-new")));
		assertFalse(BridgeSession.sessions.containsKey(id("cap-idle")));
		assertTrue(BridgeSession.sessions.containsKey(id("cap-used")));
	}

	@Test
	void atTheCapTheSessionUnusedLongestWithoutAnOpenPageIsEnded() throws Exception
	{
		long now = System.currentTimeMillis();
		openPage(session("lru-page", now - 300));
		session("lru-oldest", now - 200);
		session("lru-newer", now - 100);

		assertTrue(SessionExpiry.create(id("lru-new"), null, now, TIMEOUT, 3) != null);

		assertTrue(BridgeSession.sessions.containsKey(id("lru-page")), "an open page keeps its session");
		assertFalse(BridgeSession.sessions.containsKey(id("lru-oldest")));
		assertFalse(Files.exists(file("lru-oldest")));
		assertTrue(BridgeSession.sessions.containsKey(id("lru-newer")));
		assertTrue(BridgeSession.sessions.containsKey(id("lru-new")));
	}

	@Test
	void atTheCapWithEveryPageOpenNoSessionIsCreated() throws Exception
	{
		long now = System.currentTimeMillis();
		openPage(session("full", now - 300));

		assertNull(SessionExpiry.create(id("refused"), null, now, TIMEOUT, 1));

		assertFalse(BridgeSession.sessions.containsKey(id("refused")));
		assertTrue(BridgeSession.sessions.containsKey(id("full")));
	}

	@Test
	void frameworkParamsSetTheTimeoutAndTheCap()
	{
		assertEquals(SessionExpiry.DEFAULT_TIMEOUT_MINUTES * 60_000L, SessionExpiry.timeoutMillis());
		assertEquals(SessionExpiry.DEFAULT_MAX_SESSIONS, SessionExpiry.maxSessions());

		Server.frameworkParams.put("SESSION_TIMEOUT_MINUTES", " 30 ");
		Server.frameworkParams.put("SESSION_MAX", "5");
		assertEquals(30 * 60_000L, SessionExpiry.timeoutMillis());
		assertEquals(5, SessionExpiry.maxSessions());

		for (String bad : new String[] {"0", "-1", "12h", "1.5", ""})
		{
			Server.frameworkParams.put("SESSION_TIMEOUT_MINUTES", bad);
			Server.frameworkParams.put("SESSION_MAX", bad);
			assertEquals(SessionExpiry.DEFAULT_TIMEOUT_MINUTES * 60_000L, SessionExpiry.timeoutMillis(), bad);
			assertEquals(SessionExpiry.DEFAULT_MAX_SESSIONS, SessionExpiry.maxSessions(), bad);
		}
	}
}
