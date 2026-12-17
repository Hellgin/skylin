package com.distantmelody.framework.skylin.bridge;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.condition.EnabledIf;

/** The bridge protocol over a Unix domain socket, the transport of production (as in BridgeListener). */
@EnabledIf("unixSocketsSupported")
class BridgeProtocolUnixSocketTest extends BridgeProtocolTestBase
{
	static boolean unixSocketsSupported()
	{
		return BridgeListener.unixSocketsSupported();
	}

	@Override
	SocketChannel[] connectedPair(Path dir) throws IOException
	{
		//a short path: AF_UNIX allows 107 bytes
		Path socketFile = Files.createTempFile("sky", ".sock");
		Files.delete(socketFile);
		UnixDomainSocketAddress address = UnixDomainSocketAddress.of(socketFile);
		try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(address))
		{
			SocketChannel client = SocketChannel.open(address);
			SocketChannel accepted = server.accept();
			return new SocketChannel[] {accepted, client};
		}
		finally
		{
			Files.deleteIfExists(socketFile);
		}
	}
}
