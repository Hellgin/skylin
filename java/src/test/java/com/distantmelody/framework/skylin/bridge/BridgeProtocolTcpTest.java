package com.distantmelody.framework.skylin.bridge;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;

/** The bridge protocol over TCP, the fallback transport. */
class BridgeProtocolTcpTest extends BridgeProtocolTestBase
{
	@Override
	SocketChannel[] connectedPair(Path dir) throws IOException
	{
		try (ServerSocketChannel server = ServerSocketChannel.open().bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 1))
		{
			SocketChannel client = SocketChannel.open(server.getLocalAddress());
			client.setOption(StandardSocketOptions.TCP_NODELAY, true);
			SocketChannel accepted = server.accept();
			accepted.setOption(StandardSocketOptions.TCP_NODELAY, true);
			return new SocketChannel[] {accepted, client};
		}
	}
}
