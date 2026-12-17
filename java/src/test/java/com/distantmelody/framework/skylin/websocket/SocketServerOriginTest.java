package com.distantmelody.framework.skylin.websocket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.Test;

/** A handshake from another origin's page is refused, as RequestOrigin.php refuses its POST. */
class SocketServerOriginTest
{
	@Test
	void sameOriginPasses()
	{
		assertTrue(SocketServer.fromThisOrigin("same-origin", "https://app.example.com", "127.0.0.1:1001", ""));
		assertTrue(SocketServer.fromThisOrigin("same-origin", "", "127.0.0.1:1001", ""));
	}

	@Test
	void anotherSiteOrASiblingSubdomainIsRefused()
	{
		assertFalse(SocketServer.fromThisOrigin("cross-site", "https://evil.test", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("same-site", "https://www.example.com", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("", "https://www.example.com", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("same-site", "https://www.example.com", "127.0.0.1:1001", "app.example.com"));
	}

	@Test
	void theOriginHostMustBeTheHostTheBrowserConnectedTo()
	{
		assertTrue(SocketServer.fromThisOrigin("", "https://App.Example.com", "app.example.com:443", ""));
		assertTrue(SocketServer.fromThisOrigin("", "https://app.example.com", "127.0.0.1:1001", "app.example.com"));
		assertTrue(SocketServer.fromThisOrigin("", "https://app.example.com", "127.0.0.1:1001", "app.example.com, app.example.com:80"));
		assertTrue(SocketServer.fromThisOrigin("", "http://[::1]:8080", "[::1]:1001", ""));
	}

	@Test
	void secFetchSiteDecidesWhenTheBrowserSendsIt()
	{
		assertFalse(SocketServer.fromThisOrigin("same-site", "http://localhost", "localhost:1001", ""));
		assertFalse(SocketServer.fromThisOrigin("none", "https://app.example.com", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("cross-site", "https://app.example.com", "app.example.com", ""));
	}

	@Test
	void anOriginWithoutAHostIsRefused()
	{
		assertFalse(SocketServer.fromThisOrigin("", "null", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("cross-site", "null", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin("", "not a url", "app.example.com", ""));
	}

	@Test
	void aHandshakeWithNeitherHeaderIsNotFromAPageAndIsRefused()
	{
		assertFalse(SocketServer.fromThisOrigin("", "", "app.example.com", ""));
		assertFalse(SocketServer.fromThisOrigin(null, null, null, null));
		assertFalse(SocketServer.fromThisOrigin("cross-site", "", "app.example.com", ""));
	}

	@Test
	void theServerRefusesAHandshakeFromAnotherOriginAndOpensOneFromItsOwn() throws Exception
	{
		SocketServer server = new SocketServer(0, 1, SocketServer.DEFAULT_MAX_MESSAGE_SIZE);
		try
		{
			server.start();
			long deadline = System.currentTimeMillis() + 5000;
			while (server.getPort() <= 0 && System.currentTimeMillis() < deadline)
			{
				Thread.sleep(20);
			}
			URI uri = new URI("ws://127.0.0.1:" + server.getPort() + "/SessionSocket");
			assertFalse(connects(uri, Map.of("Origin", "https://evil.test", "Sec-Fetch-Site", "cross-site")));
			assertFalse(connects(uri, Map.of("Origin", "https://www.example.com", "X-Forwarded-Host", "app.example.com")));
			assertFalse(connects(uri, Map.of("Origin", "http://127.0.0.1", "Sec-Fetch-Site", "same-site")));
			assertTrue(connects(uri, Map.of("Origin", "http://127.0.0.1")));
			assertTrue(connects(uri, Map.of("Origin", "https://app.example.com", "X-Forwarded-Host", "app.example.com")));
			assertTrue(connects(uri, Map.of("Sec-Fetch-Site", "same-origin", "Origin", "https://app.example.com")));
			assertTrue(connects(uri, Map.of("Sec-Fetch-Site", "same-origin")));
			assertFalse(connects(uri, Map.of()));
		}
		finally
		{
			server.stop(1000);
		}
	}

	private static boolean connects(URI uri, Map<String, String> headers) throws Exception
	{
		Client client = new Client(uri, headers);
		try
		{
			return client.connectBlocking(5, TimeUnit.SECONDS);
		}
		finally
		{
			client.closeBlocking();
		}
	}

	private static class Client extends WebSocketClient
	{
		Client(URI serverUri, Map<String, String> headers)
		{
			super(serverUri, headers);
		}

		public void onOpen(ServerHandshake handshake)
		{
		}

		public void onMessage(String message)
		{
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
