package com.distantmelody.framework.skylin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.distantmelody.library.service.SUHeader;
import com.distantmelody.library.service.ServiceUtil;
import com.sun.net.httpserver.HttpServer;

/**
 * AM.eval's call to BackendEval.php needs its Sec-Fetch-Site header to arrive, as RequestOrigin refuses a POST without
 * it. HttpURLConnection, which melody-http used before 1.1.0, leaves it out without telling.
 */
class EvalRequestHeaderTest
{
	@Test
	void secFetchSiteArrives() throws Exception
	{
		AtomicReference<String> arrived = new AtomicReference<>();
		HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange ->
		{
			arrived.set(exchange.getRequestHeaders().getFirst("Sec-Fetch-Site"));
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(200, 2);
			exchange.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
			exchange.close();
		});
		server.start();
		try
		{
			byte[] answer = ServiceUtil.dataService("http://127.0.0.1:" + server.getAddress().getPort() + "/",
				"input".getBytes(StandardCharsets.UTF_8), new SUHeader("Sec-Fetch-Site", "same-origin"));
			assertEquals("ok", new String(answer, StandardCharsets.UTF_8));
			assertEquals("same-origin", arrived.get());
		}
		finally
		{
			server.stop(0);
		}
	}
}
