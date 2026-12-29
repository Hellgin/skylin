package com.distantmelody.framework.skylin.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * A pool opens a connection for each one it closed because the database had dropped it, whoever found it dead, and never
 * has more open than its size. A new pool knows its type and size before it connects. The database is a driver that
 * answers to one host.
 */
class SkylinDataSourceTest
{
	private static final int SIZE = 4;

	private static final FakeDatabase database = new FakeDatabase("pooltest");
	private static SkylinDataSource pool;

	@BeforeAll
	static void openPool() throws Exception
	{
		DriverManager.registerDriver(database);
		pool = new SkylinDataSource("pooltest", "pooltest", 1521, "db", "user", "password", SIZE, 12, "oracle");
	}

	@AfterAll
	static void closePool() throws Exception
	{
		// the pool's thread has no end: with nothing to open and nothing pooled it only sleeps
		pool.setMinConnections(0);
		pool.setMaxConnections(0);
		waitFor("the pool to empty", () -> pool.getCurrentSize() == 0);
		DriverManager.deregisterDriver(database);
	}

	@BeforeEach
	void waitUntilFull() throws Exception
	{
		waitFor("the pool to fill", () -> database.openNow() == SIZE && pool.getCurrentSize() == SIZE);
	}

	@Test
	void deadConnectionsFoundByARequestAreReplaced() throws Exception
	{
		assertDeadOnesAreReplaced(false);
	}

	@Test
	void connectionsWhoseCheckFailsAreReplacedToo() throws Exception
	{
		assertDeadOnesAreReplaced(true);
	}

	private void assertDeadOnesAreReplaced(boolean checkThrows) throws Exception
	{
		int openedBefore = database.opened.size();
		Connection inUse = pool.getConnection();
		Connection alive = pool.getConnection();
		for (FakeConnection connection : database.opened)
		{
			if (connection != database.of(inUse) && connection != database.of(alive))
			{
				connection.checkThrows = checkThrows;
				connection.dead = true;
			}
		}
		alive.close();

		// the request goes past every dead connection to the one that works, which was put back last
		assertSame(alive, pool.getConnection());
		waitFor("the dead connections to be replaced", () -> database.openNow() == SIZE && pool.getCurrentSize() == SIZE);
		Thread.sleep(1500); // the pool's thread looks every second, and must leave it at that
		assertEquals(SIZE - 2, database.opened.size() - openedBefore, "one for each dead connection, none for those in use");
		assertEquals(SIZE, pool.getCurrentSize());
		assertEquals(SIZE, database.mostOpen, "a dead connection is closed before another is opened for it");
		assertFalse(database.of(inUse).closed);
		inUse.close();
		alive.close();
	}

	@Test
	void aConnectionKilledTwiceCountsOnce() throws Exception
	{
		int openedBefore = database.opened.size();
		SkylinConnection connection = (SkylinConnection) pool.getConnection();
		connection.kill();
		connection.kill();
		assertEquals(SIZE - 1, pool.getCurrentSize());
		waitFor("the killed connection to be replaced", () -> database.opened.size() == openedBefore + 1);
		waitUntilFull();
	}

	@Test
	void aNewPoolUsesItsOwnTypeAndSizeFromTheFirstConnection() throws Exception
	{
		int pools = 20;
		FakeDatabase mysql = new FakeDatabase("starttest");
		DriverManager.registerDriver(mysql);
		int before = Server.dataSources.size();
		for (int i = 0; i < pools; i++)
		{
			Server.addDataSource("starttest" + i, "starttest", 3306, "db", "user", "password", 1, 1, "mysql");
		}
		List<DataSource> added = new ArrayList<>(Server.dataSources.subList(before, before + pools));
		try
		{
			waitFor("every pool to connect", () -> mysql.asked.size() >= pools);
			Thread.sleep(1500); // the pools' threads look every second, and must leave it at one each
			assertEquals(List.of(), mysql.asked.stream().filter(url -> !url.startsWith("jdbc:mysql://starttest:3306/db?")).toList());
			assertEquals(pools, mysql.asked.size(), "one connection for each pool");
		}
		finally
		{
			for (DataSource dataSource : added)
			{
				((SkylinDataSource) dataSource).setMinConnections(0);
				((SkylinDataSource) dataSource).setMaxConnections(0);
			}
			Server.dataSources.removeAll(added);
			waitFor("the new pools to empty", () -> mysql.openNow() == 0);
			DriverManager.deregisterDriver(mysql);
		}
	}

	private static void waitFor(String what, BooleanSupplier done) throws InterruptedException
	{
		long end = System.nanoTime() + 15_000_000_000L;
		while (!done.getAsBoolean())
		{
			assertTrue(System.nanoTime() < end, "waited too long for " + what);
			Thread.sleep(20);
		}
	}

	private static class FakeConnection
	{
		volatile boolean dead;
		volatile boolean checkThrows;
		volatile boolean closed;
		Connection connection;
	}

	private static class FakeDatabase implements Driver
	{
		final String host;
		final List<String> asked = new CopyOnWriteArrayList<>();
		final List<FakeConnection> opened = new CopyOnWriteArrayList<>();
		volatile int mostOpen;

		FakeDatabase(String host)
		{
			this.host = host;
		}

		int openNow()
		{
			return (int) opened.stream().filter(connection -> !connection.closed).count();
		}

		FakeConnection of(Connection pooled)
		{
			return opened.stream().filter(connection -> connection.connection == ((SkylinConnection) pooled).con).findFirst().orElseThrow();
		}

		@Override
		public boolean acceptsURL(String url)
		{
			return url.contains(host + ":");
		}

		@Override
		public Connection connect(String url, Properties info)
		{
			if (!acceptsURL(url))
			{
				return null;
			}
			asked.add(url);
			FakeConnection fake = new FakeConnection();
			fake.connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Connection.class }, (proxy, method, args) ->
			{
				switch (method.getName())
				{
					case "isValid":
						if (fake.checkThrows)
						{
							throw new SQLException("The check failed");
						}
						return !fake.dead;
					case "close":
						fake.closed = true;
						return null;
					default:
						throw new UnsupportedOperationException(method.getName());
				}
			});
			opened.add(fake);
			mostOpen = Math.max(mostOpen, openNow());
			return fake.connection;
		}

		@Override
		public DriverPropertyInfo[] getPropertyInfo(String url, Properties info)
		{
			return new DriverPropertyInfo[0];
		}

		@Override
		public int getMajorVersion()
		{
			return 1;
		}

		@Override
		public int getMinorVersion()
		{
			return 0;
		}

		@Override
		public boolean jdbcCompliant()
		{
			return false;
		}

		@Override
		public Logger getParentLogger()
		{
			return Logger.getGlobal();
		}
	}
}
