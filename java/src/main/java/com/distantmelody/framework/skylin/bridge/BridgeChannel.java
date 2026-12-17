package com.distantmelody.framework.skylin.bridge;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.SocketChannel;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The streams of one bridge connection's channel (a Unix domain socket, or TCP). A read that waits longer than the
 * idle timeout throws {@link SocketTimeoutException}, as {@code Socket.setSoTimeout} did: a channel has no read
 * timeout, so a read notes its deadline and one watchdog thread for all connections closes, every
 * {@value #WATCHDOG_TICK_MILLIS} ms, the channels whose read is past it. That takes no file descriptor per connection
 * and wakes no other thread per read. A write waits for as long as it takes. Only the connection's own thread may use
 * the streams.
 */
final class BridgeChannel implements Closeable
{
	static final long WATCHDOG_TICK_MILLIS = 100;

	private static final Set<BridgeChannel> open = ConcurrentHashMap.newKeySet();
	static
	{
		Executors.newSingleThreadScheduledExecutor(r ->
		{
			Thread t = new Thread(r, "skylin-bridge-idle-watchdog");
			t.setDaemon(true);
			return t;
		}).scheduleWithFixedDelay(BridgeChannel::expireWaitingReads, WATCHDOG_TICK_MILLIS, WATCHDOG_TICK_MILLIS, TimeUnit.MILLISECONDS);
	}

	private final SocketChannel channel;
	private final long idleTimeoutNanos;
	/** System.nanoTime() by which the read in progress must have returned; 0 when no read is waiting */
	private long readDeadline;
	private boolean expired;

	final InputStream in = new InputStream()
	{
		@Override
		public int read() throws IOException
		{
			byte[] b = new byte[1];
			return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
		}

		@Override
		public int read(byte[] b, int off, int len) throws IOException
		{
			if (len == 0)
			{
				return 0;
			}
			return timedRead(ByteBuffer.wrap(b, off, len));
		}
	};

	final OutputStream out = new OutputStream()
	{
		@Override
		public void write(int b) throws IOException
		{
			write(new byte[] {(byte) b}, 0, 1);
		}

		@Override
		public void write(byte[] b, int off, int len) throws IOException
		{
			ByteBuffer buffer = ByteBuffer.wrap(b, off, len);
			while (buffer.hasRemaining())
			{
				channel.write(buffer);
			}
		}
	};

	BridgeChannel(SocketChannel channel, int idleTimeoutMillis)
	{
		this.channel = channel;
		this.idleTimeoutNanos = TimeUnit.MILLISECONDS.toNanos(idleTimeoutMillis);
		if (idleTimeoutMillis > 0)
		{
			open.add(this);
		}
	}

	private int timedRead(ByteBuffer buffer) throws IOException
	{
		if (idleTimeoutNanos <= 0)
		{
			return channel.read(buffer);
		}
		synchronized (this)
		{
			readDeadline = (System.nanoTime() + idleTimeoutNanos) | 1;
		}
		int n;
		try
		{
			n = channel.read(buffer);
		}
		catch (AsynchronousCloseException e)
		{
			n = -1;
			if (!hasExpired())
			{
				throw e;
			}
		}
		finally
		{
			synchronized (this)
			{
				readDeadline = 0;
			}
		}
		//the watchdog may close the channel just after the read returned, but never once readDeadline is 0
		if (hasExpired())
		{
			throw new SocketTimeoutException("no data for " + TimeUnit.NANOSECONDS.toMillis(idleTimeoutNanos) + " ms");
		}
		return n;
	}

	private synchronized boolean hasExpired()
	{
		return expired;
	}

	private static void expireWaitingReads()
	{
		long now = System.nanoTime();
		for (BridgeChannel c:open)
		{
			c.expireIfPast(now);
		}
	}

	private void expireIfPast(long now)
	{
		synchronized (this)
		{
			if (readDeadline == 0 || now - readDeadline < 0)
			{
				return;
			}
			expired = true;
		}
		try
		{
			close();
		}
		catch (IOException e)
		{
		}
	}

	boolean isOpen()
	{
		return channel.isOpen();
	}

	@Override
	public void close() throws IOException
	{
		open.remove(this);
		channel.close();
	}
}
