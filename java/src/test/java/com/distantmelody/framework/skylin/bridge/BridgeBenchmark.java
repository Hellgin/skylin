package com.distantmelody.framework.skylin.bridge;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.distantmelody.framework.skylin.server.Server;
import com.distantmelody.framework.skylin.server.SkylinServletContext;

/**
 * Times the bridge over a Unix domain socket: round trips on one connection, with a small and a large value, and whole
 * requests (connect, bind the session, one call, close). PHP is played by the JDK's own Unix socket client, so only
 * the server side differs between transport implementations. Run with {@code -Dskylin.benchmark=true}.
 */
@EnabledIfSystemProperty(named = "skylin.benchmark", matches = "true")
class BridgeBenchmark
{
	static final String SESSION = "benchmark-session-0123456789abcdef";
	static final int ROUNDS = 5;

	Path socketFile;
	Closeable server;

	@BeforeEach
	void start() throws Exception
	{
		Server.bridgeSessionHandler = new BridgeSessionHandler();
		socketFile = Files.createTempFile("sky", ".sock");
		Files.delete(socketFile);
		server = listen(socketFile);
		try (Client c = new Client(socketFile))
		{
			c.call(PhpWire.utf8("8," + SESSION));
		}
		BridgeSession.sessions.get(SESSION).objects.put(1, new EchoTarget());
	}

	@AfterEach
	void stop() throws IOException
	{
		server.close();
		Files.deleteIfExists(socketFile);
		BridgeSession.sessions.remove(SESSION);
	}

	/** Accepts connections the way BridgeListener does and gives each to a BridgeConnection. */
	static Closeable listen(Path file) throws IOException
	{
		ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(file), 50);
		Thread accepting = new Thread(() ->
		{
			while (server.isOpen())
			{
				try
				{
					SocketChannel s = server.accept();
					new BridgeConnection(s, new SkylinServletContext());
				}
				catch (IOException e)
				{
				}
			}
		});
		accepting.setDaemon(true);
		accepting.start();
		return server;
	}

	/** PHP's side of one connection. */
	static class Client implements Closeable
	{
		final SocketChannel channel;
		final InputStream in;
		final OutputStream out;

		Client(Path file) throws IOException
		{
			channel = SocketChannel.open(StandardProtocolFamily.UNIX);
			channel.connect(UnixDomainSocketAddress.of(file));
			in = Channels.newInputStream(channel);
			out = Channels.newOutputStream(channel);
		}

		byte[] call(byte[] payload) throws IOException
		{
			return callFrame(PhpWire.frame(payload));
		}

		byte[] callFrame(byte[] frame) throws IOException
		{
			out.write(frame);
			int size = Integer.parseInt(new String(in.readNBytes(7), StandardCharsets.US_ASCII), 16);
			byte[] body = in.readNBytes(size);
			if (body.length != size || body[0] != '3')
			{
				throw new IOException("bad reply");
			}
			return body;
		}

		@Override
		public void close() throws IOException
		{
			channel.close();
		}
	}

	@Test
	void roundTripsWithASmallValue() throws Exception
	{
		roundTrips("small value (5 bytes)", "hello", 20_000, 20_000);
	}

	@Test
	void roundTripsWithALargeValue() throws Exception
	{
		roundTrips("large value (256 KB)", "x".repeat(256 * 1024), 200, 200);
	}

	private void roundTrips(String what, String value, int warmup, int count) throws Exception
	{
		byte[] bind = PhpWire.frame(PhpWire.utf8("h," + SESSION));
		byte[] echo = PhpWire.frame(PhpWire.call(1, "echo", value));
		try (Client c = new Client(socketFile))
		{
			c.callFrame(bind);
			for (int i = 0; i < warmup; i++)
			{
				c.callFrame(echo);
			}
			long[][] rounds = new long[ROUNDS][count];
			for (long[] times:rounds)
			{
				for (int i = 0; i < count; i++)
				{
					long start = System.nanoTime();
					c.callFrame(echo);
					times[i] = System.nanoTime() - start;
				}
			}
			report("round trip, " + what, rounds);
		}
	}

	@Test
	void requests() throws Exception
	{
		byte[] bind = PhpWire.frame(PhpWire.utf8("h," + SESSION));
		byte[] echo = PhpWire.frame(PhpWire.call(1, "echo", "hello"));
		for (int i = 0; i < 1_000; i++)
		{
			request(bind, echo);
		}
		long[][] rounds = new long[ROUNDS][2_000];
		for (long[] times:rounds)
		{
			for (int i = 0; i < times.length; i++)
			{
				long start = System.nanoTime();
				request(bind, echo);
				times[i] = System.nanoTime() - start;
			}
		}
		report("request (connect, bind, one call, close)", rounds);
	}

	private void request(byte[] bind, byte[] echo) throws IOException
	{
		try (Client c = new Client(socketFile))
		{
			c.callFrame(bind);
			c.callFrame(echo);
		}
	}

	/** Prints, per round, the median and the 99th percentile in microseconds. */
	private static void report(String what, long[][] rounds)
	{
		StringBuilder b = new StringBuilder("BENCHMARK " + what + ": median / p99 in us per round:");
		for (long[] times:rounds)
		{
			long[] sorted = times.clone();
			Arrays.sort(sorted);
			b.append(String.format("  %.1f / %.1f", sorted[sorted.length / 2] / 1000.0, sorted[sorted.length * 99 / 100] / 1000.0));
		}
		System.out.println(b);
	}
}
