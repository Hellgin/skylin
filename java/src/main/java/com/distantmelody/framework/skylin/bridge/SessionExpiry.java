package com.distantmelody.framework.skylin.bridge;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.ServletContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.distantmelody.framework.skylin.server.Server;
import com.distantmelody.framework.skylin.util.Util;

/**
 * Ends the bridge sessions nobody uses any more, and keeps their number bounded.
 * <p>
 * A session is used by every PHP request for it and by every message its pages send over the WebSocket, except the
 * {@code CONNECTED} and {@code PING} that the framework sends by itself ({@link BridgeSession#touch()}; those set
 * {@link BridgeSession#lastPing}). A page left open without use therefore does not keep its session: when the session
 * ends, the page reconnects, is told to reload, and starts a new one.
 * A session unused for longer than {@code SESSION_TIMEOUT_MINUTES} (default 720, 12 hours) is ended by
 * {@link #sweep()}, which {@link ContinuousLogic} runs every minute: its WebSockets are closed, it leaves
 * {@link BridgeSession#sessions} and its PHP session file is deleted. A session that a request holds is left for the
 * next sweep. Session files without a session (left by a restart) are deleted too, and so are the renewed ids
 * ({@link #renewId}) older than {@link #RENEWED_ID_MILLIS}.
 * <p>
 * Sessions are only created by {@link #create}, for an id PHP made or accepted, and never for a cookie
 * {@code restless.php} receives ({@link #bindExisting}). At {@code SESSION_MAX} sessions (default 10000) the unused
 * ones are ended first, then the one unused longest that has no WebSocket open; when every session has a page open, no
 * session is created.
 */
public final class SessionExpiry
{
	private static final Logger LOG = LoggerFactory.getLogger(SessionExpiry.class);

	public static final long DEFAULT_TIMEOUT_MINUTES = 720;
	public static final int DEFAULT_MAX_SESSIONS = 10000;
	/** How long a session file without a session is kept, for the request that is about to create its session. */
	static final long ORPHAN_FILE_GRACE_MILLIS = 60_000;
	/**
	 * How long the id a session gave up ({@link #renewId}) is known as renewed: long enough for the requests and the
	 * WebSocket reconnects the browser sent before the response with the new cookie arrived.
	 */
	public static final long RENEWED_ID_MILLIS = 30_000;
	private static final long WARNING_INTERVAL_MILLIS = 60_000;

	private static final SecureRandom RANDOM = new SecureRandom();

	/** The ids sessions gave up ({@link #renewId}), with the time they did; {@link #sweep()} drops the ones over RENEWED_ID_MILLIS. */
	static final ConcurrentHashMap<String, Long> renewedIds = new ConcurrentHashMap<String, Long>();

	private static long lastFullWarning;

	private SessionExpiry()
	{
	}

	/** SESSION_TIMEOUT_MINUTES in milliseconds. */
	public static long timeoutMillis()
	{
		return positive("SESSION_TIMEOUT_MINUTES", DEFAULT_TIMEOUT_MINUTES) * 60_000L;
	}

	/** SESSION_MAX. */
	public static int maxSessions()
	{
		return (int) Math.min(Integer.MAX_VALUE, positive("SESSION_MAX", DEFAULT_MAX_SESSIONS));
	}

	/** The framework param as a whole number of at least 1; the default when it is not set, a warning when it is not valid. */
	static long positive(String name, long defaultValue)
	{
		String value = Util.getFrameworkParam(name);
		if (value == null || value.isBlank())
		{
			return defaultValue;
		}
		try
		{
			long number = Long.parseLong(value.trim());
			if (number > 0)
			{
				return number;
			}
		}
		catch (NumberFormatException e)
		{
		}
		LOG.warn("{} '{}' is not a whole number of at least 1; using {}", name, value, Long.valueOf(defaultValue));
		return defaultValue;
	}

	/** Ends the sessions unused for longer than SESSION_TIMEOUT_MINUTES and deletes the session files nobody holds. */
	public static void sweep()
	{
		sweep(System.currentTimeMillis(), timeoutMillis());
	}

	static void sweep(long now, long timeout)
	{
		renewedIds.values().removeIf(at -> now - at.longValue() >= RENEWED_ID_MILLIS);
		int ended = endIdle(now, timeout);
		if (ended > 0)
		{
			LOG.info("Ended {} session(s) unused for more than {} minutes; {} left", Integer.valueOf(ended),
				Long.valueOf(timeout / 60_000), Integer.valueOf(BridgeSession.sessions.size()));
		}
		Server.bridgeSessionHandler.deleteOrphanFiles(now - ORPHAN_FILE_GRACE_MILLIS);
	}

	private static int endIdle(long now, long timeout)
	{
		int ended = 0;
		for (BridgeSession session : BridgeSession.sessions.values())
		{
			if (now - session.lastActivity > timeout && end(session, now, timeout))
			{
				ended++;
			}
		}
		return ended;
	}

	/**
	 * Ends the session unless a request holds it or it was used again within the timeout (checked again once the lock is
	 * taken, as a request touches the session before it waits for the lock).
	 */
	private static boolean end(BridgeSession session, long now, long timeout)
	{
		if (!session.tryLock())
		{
			return false;
		}
		try
		{
			if (now - session.lastActivity <= timeout)
			{
				return false;
			}
			session.destroy();
			Server.bridgeSessionHandler.deleteSessionFile(session.getId());
			return true;
		}
		finally
		{
			session.releaseLock();
		}
	}

	/**
	 * Moves the session to a new id when {@link BridgeSession#renewId()} asked for one (bridge command i, which PHP sends
	 * once the request closed the session): under the session's lock a new random id, 32 hex digits as PHP's
	 * BridgeSessionHandler makes them, takes the old id's place in {@link BridgeSession#sessions} and in the session
	 * file's name. The session keeps its objects; its WebSockets, opened with the old id, are closed, and a connection
	 * opened with the old id that was not registered yet is closed at its next message (SocketServer). The old id is
	 * unknown from then on, and for RENEWED_ID_MILLIS {@link #isRenewedId} says it was renewed. Null when no new id was
	 * asked for, the session has ended, or its file could not be moved.
	 */
	static String renewId(BridgeSession session)
	{
		session.getLock();
		try
		{
			String old = session.getId();
			if (!session.idRenewal || BridgeSession.sessions.get(old) != session)
			{
				return null;
			}
			String id;
			//the monitor of create, so no new session takes the id; create only tries session locks, so this cannot deadlock
			synchronized (SessionExpiry.class)
			{
				do
				{
					id = newId();
				}
				while (BridgeSession.sessions.containsKey(id));
				if (!Server.bridgeSessionHandler.moveSessionFile(old, id))
				{
					return null;
				}
				BridgeSession.sessions.put(id, session);
				session.id = id;
				//known as renewed before it leaves sessions, so a request or a handshake always finds it one or the other
				renewedIds.put(old, Long.valueOf(System.currentTimeMillis()));
				BridgeSession.sessions.remove(old, session);
				session.idRenewal = false;
			}
			session.closeSockets();
			return id;
		}
		finally
		{
			session.releaseLock();
		}
	}

	/**
	 * True when a session gave the id up for a new one ({@link #renewId}) less than RENEWED_ID_MILLIS ago. Such an id
	 * reaches nothing: it only tells that the browser sent it before the response with the new cookie arrived, so it
	 * is refused without a new session (bridge command {@code b,8}) and without a reload (SocketServer).
	 */
	public static boolean isRenewedId(String id)
	{
		return isRenewedId(id, System.currentTimeMillis());
	}

	static boolean isRenewedId(String id, long now)
	{
		Long at = id == null ? null : renewedIds.get(id);
		return at != null && now - at.longValue() < RENEWED_ID_MILLIS;
	}

	private static String newId()
	{
		byte[] bytes = new byte[16];
		RANDOM.nextBytes(bytes);
		return HexFormat.of().formatHex(bytes);
	}

	/** The session the JVM holds for the id, marked as used; null when there is none. Never creates one. */
	public static BridgeSession bindExisting(String id)
	{
		BridgeSession session = BridgeSession.isValidId(id) ? BridgeSession.sessions.get(id) : null;
		if (session != null)
		{
			session.touch();
		}
		return session;
	}

	/**
	 * The session of an id that PHP made or accepted (bridge command 8): the one the JVM holds, or a new one. Null when
	 * SESSION_MAX sessions exist and every one of them has a page open.
	 */
	public static BridgeSession create(String id, ServletContext context)
	{
		return create(id, context, System.currentTimeMillis(), timeoutMillis(), maxSessions());
	}

	static synchronized BridgeSession create(String id, ServletContext context, long now, long timeout, int max)
	{
		BridgeSession session = bindExisting(id);
		if (session != null)
		{
			return session;
		}
		if (BridgeSession.sessions.size() >= max)
		{
			endIdle(now, timeout);
		}
		if (BridgeSession.sessions.size() >= max)
		{
			endLeastRecentlyUsedWithoutSocket(now);
		}
		if (BridgeSession.sessions.size() >= max)
		{
			warnFull(now, "every session has a page open; no new session was created");
			return null;
		}
		session = new BridgeSession(id, context);
		BridgeSession.sessions.put(id, session);
		return session;
	}

	private static void endLeastRecentlyUsedWithoutSocket(long now)
	{
		BridgeSession oldest = null;
		for (BridgeSession session : BridgeSession.sessions.values())
		{
			if (!session.isLocked() && !session.hasOpenSocket() && (oldest == null || session.lastActivity < oldest.lastActivity))
			{
				oldest = session;
			}
		}
		if (oldest != null && end(oldest, now, -1))
		{
			warnFull(now, "ended the session unused longest that had no page open");
		}
	}

	/** At most one warning a minute, so that a flood of new sessions does not flood the log. */
	private static void warnFull(long now, String what)
	{
		if (now - lastFullWarning >= WARNING_INTERVAL_MILLIS)
		{
			lastFullWarning = now;
			LOG.warn("SESSION_MAX ({}) sessions reached: {}", Integer.valueOf(BridgeSession.sessions.size()), what);
		}
	}
}
