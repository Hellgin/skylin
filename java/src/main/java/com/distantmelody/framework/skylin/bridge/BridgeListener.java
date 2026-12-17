package com.distantmelody.framework.skylin.bridge;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.net.UnixDomainSocketAddress;
import java.net.UnknownHostException;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.distantmelody.framework.skylin.websocket.SocketServer;

public class BridgeListener implements Runnable {
	private static final Logger LOG = LoggerFactory.getLogger(BridgeListener.class);

    private ServletContext context = null;
    Thread thread;
	ServerSocketChannel serverSocket;
	File socketFile;//only set when the bridge listens on a Unix domain socket
	boolean running = true;
	
	public static final int TCP_PORT = 1400;

	/**
	 * Path of the bridge Unix domain socket. Fixed by design, there is no configuration on either side: the PHP
	 * frontend has its own implementation (skylinBridgeSocketPath in BridgeConnection.php) that must return the same
	 * path. Each OS's place for the sockets of services: Linux and any other OS /run/skylin/bridge.sock; Windows 10+
	 * C:\ProgramData\skylin\bridge.sock; macOS /tmp/skylin/bridge.sock (macOS has no /run that a service user may write
	 * in). The directory has to be usable by the JVM and by the web server's PHP.
	 *
	 * @param osName value of the os.name system property
	 */
	public static String bridgeSocketPath(String osName)
	{
		String os = osName == null ? "" : osName.toLowerCase();
		if (os.contains("windows")) return "C:\\ProgramData\\skylin\\bridge.sock";
		if (os.contains("mac") || os.contains("darwin")) return "/tmp/skylin/bridge.sock";
		return "/run/skylin/bridge.sock";
	}

	public static File getSocketFile()
	{
		return new File(bridgeSocketPath(System.getProperty("os.name")));
	}

	/**
	 * The one rule that picks the bridge transport (the PHP side applies the same rule, see skylinBridgeUsesTcp in
	 * BridgeConnection.php): the Unix domain socket whenever it is supported, TCP 127.0.0.1:1400 otherwise (in
	 * practice only Windows before 10 1803). Support is probed on every OS, not derived from the OS name or version:
	 * PHP under Apache on Windows reports "Windows 8" (the httpd.exe has no compatibility manifest), so a version
	 * check would be wrong there. If the two probes ever disagree, that is a setup problem and the bridge does not
	 * connect.
	 */
	public static boolean useTcpTransport()
	{
		return !unixSocketsSupported();
	}

	/** Whether this JVM can open an AF_UNIX socket on this OS. */
	public static boolean unixSocketsSupported()
	{
		try (SocketChannel probe = SocketChannel.open(StandardProtocolFamily.UNIX))
		{
			return true;
		}
		catch (UnsupportedOperationException | IOException e)
		{
			return false;
		}
	}
	private void deleteSocketFile()
	{
		if (socketFile == null) return;
		try {Files.deleteIfExists(socketFile.toPath());} catch (IOException e) {LOG.warn("Unable to delete bridge socket file " + socketFile + ": " + e);}
	}

	ContinuousLogic continuousLogic;
	SocketServer socketServer;

	/*
    public void contextDestroyed(ServletContextEvent event) {
        this.context = null;
        running = false;
        continuousLogic.running = false;
        try 
        {
			serverSocket.close();
		}
        catch (IOException e) 
        {
			e.printStackTrace();
		}
    }*/

    public void contextInitialized(ServletContextEvent event) {
        this.context = event.getServletContext();
		try 
		{
			if (useTcpTransport())
			{
				serverSocket = ServerSocketChannel.open().bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), TCP_PORT), 50);
				LOG.warn("Bridge listening on TCP 127.0.0.1:" + TCP_PORT + " (no Unix socket support on this Windows). Applications will run slower.");
			}
			else
			{
				//Unix domain socket: Linux, macOS and Windows 10+ (AF_UNIX) alike, at a fixed path per OS.
				socketFile = getSocketFile();
				if (socketFile.getPath().getBytes(StandardCharsets.UTF_8).length > 107)
				{
					throw new IOException("Bridge socket path is too long (limit is 107 bytes for AF_UNIX): " + socketFile);
				}
				File dir = socketFile.getParentFile();
				//Created with the default permissions. If the web server's PHP runs as another user than this JVM, the directory (and
				//the socket file) must allow both; nothing is widened here, the bridge has no authentication.
				if (dir != null && !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())
				{
					throw new IOException("Cannot create the bridge socket directory " + dir + ": create it once for the user of this JVM"
						+ " (on Linux /run belongs to root and is emptied at boot: systemd RuntimeDirectory=skylin, or create it in the container image)");
				}
				deleteSocketFile();//a crashed or killed server leaves its socket file behind (always on Windows)
				serverSocket = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socketFile.toPath()), 50);
				LOG.info("Bridge listening on unix socket " + socketFile);
			}
		} 
		catch (IOException e) 
		{
			e.printStackTrace();
			return;
		}
        thread = new Thread(this);
        thread.start();
        
        continuousLogic = new ContinuousLogic();
        
        try 
        {
			socketServer = new SocketServer(1001,500);
			socketServer.setReuseAddr(true);
			socketServer.start();
		} 
        catch (UnknownHostException e) 
        {
			e.printStackTrace();
		}
        
        Runtime.getRuntime().addShutdownHook(new Thread() {public void run() {
        	try {socketServer.stop();} catch (Exception e) {e.printStackTrace();}
        	try {serverSocket.close();}catch (Exception e) {e.printStackTrace();}
        	deleteSocketFile();
        	socketServer.closeAllConnections();
		}});
        
    }
	/**
	 * How long the listener pauses after it could not take a connection: the JVM has as many files open as the OS
	 * allows, or the OS refused another thread.
	 */
	static final int ACCEPT_RETRY_MILLIS = 100;

	public void run()
	{
		boolean failing = false;
		while (running && serverSocket.isOpen())
		{
			SocketChannel client;
			try
			{
    		    client = serverSocket.accept();
			}
			catch (IOException e)
			{
				if (!running || !serverSocket.isOpen())
				{
					break;
				}
				if (!failing)
				{
					LOG.error("The bridge cannot accept connections; retrying every " + ACCEPT_RETRY_MILLIS + " ms", e);
					failing = true;
				}
				if (!pause())
				{
					break;
				}
				continue;
			}
			try
			{
    		    if (socketFile == null) client.setOption(StandardSocketOptions.TCP_NODELAY, true);
    		    new BridgeConnection(client,context);
				if (failing)
				{
					LOG.info("The bridge takes connections again");
					failing = false;
				}
			}
			catch (IOException e)
			{
				LOG.warn("Closing a bridge connection that could not be set up: " + e);
				try {client.close();} catch (IOException closing) {}
			}
			catch (OutOfMemoryError e)
			{
				//BridgeConnection has closed the socket; this request fails, the next ones may get a thread again
				if (!failing)
				{
					LOG.error("The bridge cannot start a thread for a connection; refusing connections that get none, pausing "
						+ ACCEPT_RETRY_MILLIS + " ms each time", e);
					failing = true;
				}
				if (!pause())
				{
					break;
				}
			}
		}
	}

	/** @return false when the listener was interrupted and has to stop */
	private static boolean pause()
	{
		try
		{
			Thread.sleep(ACCEPT_RETRY_MILLIS);
			return true;
		}
		catch (InterruptedException interrupted)
		{
			Thread.currentThread().interrupt();
			return false;
		}
	}
}