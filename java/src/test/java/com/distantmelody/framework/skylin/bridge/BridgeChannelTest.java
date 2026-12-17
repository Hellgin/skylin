package com.distantmelody.framework.skylin.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The idle timeout of a bridge connection's reads, enforced by the watchdog thread. */
class BridgeChannelTest
{
	SocketChannel server;
	SocketChannel peer;

	@BeforeEach
	void connect() throws IOException
	{
		try (ServerSocketChannel listener = ServerSocketChannel.open().bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 1))
		{
			peer = SocketChannel.open(listener.getLocalAddress());
			server = listener.accept();
		}
	}

	@AfterEach
	void close() throws IOException
	{
		server.close();
		peer.close();
	}

	@Test
	void readsThatGetTheirDataInTimeLeaveTheChannelOpen() throws Exception
	{
		BridgeChannel channel = new BridgeChannel(server, 400);
		for (int i = 0; i < 3; i++)
		{
			Thread writer = new Thread(() ->
			{
				try
				{
					Thread.sleep(150);
					peer.write(ByteBuffer.wrap(new byte[] {42}));
				}
				catch (Exception e)
				{
				}
			});
			writer.start();
			assertEquals(42, channel.in.read(), "the read waits for data that comes before the timeout");
			writer.join();
		}
		Thread.sleep(600);
		assertTrue(channel.isOpen(), "the timers of reads that finished never close the channel");
	}

	@Test
	void aReadThatWaitsTooLongThrowsAndClosesTheChannel() throws Exception
	{
		BridgeChannel channel = new BridgeChannel(server, 200);
		long start = System.nanoTime();
		assertThrows(SocketTimeoutException.class, () -> channel.in.read());
		long waited = (System.nanoTime() - start) / 1_000_000;
		assertTrue(waited >= 150 && waited < 5000, "waited " + waited + " ms");
		assertFalse(channel.isOpen());
	}

	@Test
	void aReadAfterTheTimeoutOfAnEarlierReadIsNotAffected() throws Exception
	{
		BridgeChannel channel = new BridgeChannel(server, 300);
		peer.write(ByteBuffer.wrap(new byte[] {1, 2}));
		assertEquals(1, channel.in.read());
		Thread.sleep(500);//longer than the timeout, but no read was waiting
		assertEquals(2, channel.in.read(), "time between reads does not count, only time a read waits");
		assertTrue(channel.isOpen());
	}
}
