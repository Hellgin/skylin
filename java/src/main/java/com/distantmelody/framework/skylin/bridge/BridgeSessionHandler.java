package com.distantmelody.framework.skylin.bridge;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The PHP session handler (command {@code b} of the bridge, PHP class BridgeSessionHandler): keeps the PHP session
 * files and the lock that serializes the requests of one session.
 * <p>
 * Session data is the string PHP's {@code serialize()} made, which contains byte lengths ({@code s:5:"abcde";}) and
 * can contain any byte. It is therefore never converted to a String here: the bytes that PHP wrote are the bytes
 * that are stored and the bytes that PHP reads back.
 * <p>
 * The session id comes from the browser's cookie and becomes part of a file name, so every command refuses an id that
 * {@link BridgeSession#isValidId} does not accept, and a file that would not be directly inside the save path.
 */
public class BridgeSessionHandler 
{
	private static final Logger LOG = LoggerFactory.getLogger(BridgeSessionHandler.class);

	String savepath;

	private static byte[] reply(String text)
	{
		return text.getBytes(StandardCharsets.UTF_8);
	}

	/** The session file of the id, or null (logged) when the id is not valid or the file would be outside the save path. */
	private Path sessionFile(String id)
	{
		if (!BridgeSession.isValidId(id) || savepath == null)
		{
			LOG.warn("Session handler: refused a session id that is not 22 to 128 letters, digits and '-'");
			return null;
		}
		Path dir = Path.of(savepath).toAbsolutePath().normalize();
		Path file = dir.resolve("sess1_" + id).normalize();
		if (!dir.equals(file.getParent()))
		{
			LOG.warn("Session handler: refused a session file outside the save path");
			return null;
		}
		return file;
	}
	
	private byte[] open(String sp, String sessionName,String id) {
		if (savepath == null)
		{
			savepath = sp;
		}
		if (id.isEmpty())
		{
			//no cookie, or one PHP does not send: PHP makes a new id next
			return makeSavePath();
		}
		Path file = sessionFile(id);
		if (file == null)
		{
			return reply("false");
		}

		BridgeSession session = BridgeSession.sessions.get(id);
		if (session != null)
		{
			session.touch();
			session.getLock();
		}
		else
		{
			try 
			{
				Files.deleteIfExists(file);
			} 
			catch (IOException e) 
			{
				e.printStackTrace();
			}
		}
		return makeSavePath();
	}

	private byte[] makeSavePath()
	{
		try
		{
			new File(savepath).mkdirs();
			return reply("true");
		}
		catch (Exception e)
		{
			return reply("false");
		}
	}
	
	private byte[] read(String id) {
		Path file = sessionFile(id);
		if (file == null)
		{
			return reply("");
		}
		try 
		{
			return Files.readAllBytes(file);
		} 
		catch (NoSuchFileException e)
		{
			
		}
		catch (IOException e) 
		{
			e.printStackTrace();
		}
		return reply("");
	}
	
	private byte[] write(String id, byte[] data) {
		Path file = sessionFile(id);
		if (file == null)
		{
			return reply("false");
		}
		try
		{
			Files.write(file, data);
			return reply("true");
		}
		catch(Exception e)
		{
			e.printStackTrace();
		}
		return reply("");
	}
	
	private byte[] close(String id) {
		BridgeSession session = BridgeSession.sessions.get(id);
		if (session != null)
		{
			session.releaseLock();
			if (session.idRenewal)
			{
				return reply("renew");
			}
		}
		return reply("true");
	}

	private byte[] destroy(String id) {
		Path file = sessionFile(id);
		if (file == null)
		{
			return reply("false");
		}

		BridgeSession session = BridgeSession.sessions.get(id);
		if (session != null)
		{
			session.getLock();
			//BridgeSession.sessions.remove(id);
			session.destroy();
		}
		try
		{
			Files.deleteIfExists(file);
			return reply("true");
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
		finally
		{
			if (session != null)
			{
				session.releaseLock();
			}
		}
		return reply("false");

		//return "".getBytes();
	}

	/** PHP's validateId (session.use_strict_mode): only a session the JVM holds or has a file of is taken from a cookie. */
	private byte[] exists(String id) {
		Path file = sessionFile(id);
		if (file == null)
		{
			return reply("false");
		}
		return reply(BridgeSession.sessions.containsKey(id) || Files.exists(file) ? "true" : "false");
	}

	/** Whether a session gave the id up for a new one within SessionExpiry.RENEWED_ID_MILLIS (asked before session_start). */
	private byte[] renewed(String id) {
		return reply(BridgeSession.isValidId(id) && SessionExpiry.isRenewedId(id) ? "true" : "false");
	}

	/** PHP's gc: nothing to do, the JVM ends sessions by their own activity (SessionExpiry), whatever gc_maxlifetime says. */
	private byte[] gc() {
		return reply("true");
	}

	/** Deletes the session file of the id, if there is one. */
	void deleteSessionFile(String id)
	{
		Path file = savepath == null ? null : sessionFile(id);
		if (file == null)
		{
			return;
		}
		try
		{
			Files.deleteIfExists(file);
		}
		catch (IOException e)
		{
			LOG.warn("Could not delete a session file", e);
		}
	}

	/** Gives the session file of an id the name of another id (a renewed session id); true when there was no file to move. */
	boolean moveSessionFile(String from, String to)
	{
		Path source = savepath == null ? null : sessionFile(from);
		Path target = savepath == null ? null : sessionFile(to);
		if (source == null || target == null)
		{
			return false;
		}
		try
		{
			Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
			return true;
		}
		catch (NoSuchFileException e)
		{
			return true;
		}
		catch (IOException e)
		{
			LOG.warn("Could not move a session file to the session's new id", e);
			return false;
		}
	}

	/** Deletes the session files of sessions the JVM does not hold that were last written before the given time. */
	void deleteOrphanFiles(long writtenBefore)
	{
		if (savepath == null)
		{
			return;
		}
		String[] names = new File(savepath).list();
		if (names == null)
		{
			return;
		}
		int deleted = 0;
		for (String name : names)
		{
			String id = name.startsWith("sess1_") ? name.substring(6) : null;
			if (id == null || !BridgeSession.isValidId(id) || BridgeSession.sessions.containsKey(id))
			{
				continue;
			}
			Path file = sessionFile(id);
			try
			{
				if (Files.getLastModifiedTime(file).toMillis() < writtenBefore && Files.deleteIfExists(file))
				{
					deleted++;
				}
			}
			catch (NoSuchFileException e)
			{
			}
			catch (IOException e)
			{
				LOG.warn("Could not delete a session file without a session", e);
			}
		}
		if (deleted > 0)
		{
			LOG.info("Deleted {} session file(s) without a session", Integer.valueOf(deleted));
		}
	}
	
	/**
	 * Runs one session command. {@code d} is the data of the bridge command {@code b}: {@code <command>[,<data>]}.
	 * Commands: 1 open ({@code <save path>,<session id>,<session name>}; an empty id when PHP makes a new one), 2 read ({@code <id>}), 3 write
	 * ({@code <id>,<session data>}: everything after the comma is the data, byte-exact, commas and all), 4 close ({@code true}, or
	 * {@code renew} when the session asked for a new id, {@link BridgeSession#renewId()}),
	 * 5 destroy, 6 gc (does nothing, see {@link SessionExpiry}), 7 exists ({@code <id>}: {@code true} when the JVM holds the session or has its file),
	 * 8 renewed ({@code <id>}: {@code true} when a session gave the id up for a new one less than
	 * {@link SessionExpiry#RENEWED_ID_MILLIS} ago, {@link SessionExpiry#isRenewedId}).
	 */
	public byte[] process(ByteReader d)
	{
		String command = d.token(',');
		
		if ("1".equals(command))
		{
			String savePath = d.token(',');
			String id = d.token(',');
			String sessionName = d.string();
			return open(savePath,sessionName,id);
		}
		else if ("2".equals(command))
		{
			return read(d.string());
		}
		else if ("3".equals(command))
		{		
			String id = d.token(',');
			return write(id,d.bytes());
		}
		else if ("4".equals(command))
		{
			return close(d.string());
		}
		else if ("5".equals(command))
		{
			return destroy(d.string());
		}
		else if ("6".equals(command))
		{
			return gc();
		}
		else if ("7".equals(command))
		{
			return exists(d.string());
		}
		else if ("8".equals(command))
		{
			return renewed(d.string());
		}
		return reply("");
	}
}
