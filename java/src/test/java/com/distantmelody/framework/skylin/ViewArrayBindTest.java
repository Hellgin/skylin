package com.distantmelody.framework.skylin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * {@link View#setBindVarArray} on PostgreSQL creates the array on the connection that runs the query, binds a null
 * array as {@code Types.ARRAY}, and on MySQL reports that the database has no array type.
 */
class ViewArrayBindTest
{
	static class TypedAM extends AM
	{
		private final String type;

		TypedAM(String type)
		{
			this.type = type;
		}

		@Override
		protected String getDataSourceType()
		{
			return type;
		}
	}

	static class Orders extends View
	{
		Orders(AM am)
		{
			super(am);
			setQuery("select ID from ORDERS where ID = any(:ids)");
			setColumnNames("id");
			setColumnTypes(BigDecimal.class);
		}
	}

	/** A connection that records what is created on it and bound to its statements, and returns no rows. */
	static class FakeConnection
	{
		final List<String> calls = new ArrayList<>();
		final List<Object[]> created = new ArrayList<>();
		final Array array = (Array) Proxy.newProxyInstance(Array.class.getClassLoader(), new Class<?>[] {Array.class},
			(proxy, method, args) -> null);

		Connection connection()
		{
			return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
				(proxy, method, args) -> switch (method.getName())
				{
					case "createArrayOf" ->
					{
						calls.add("createArrayOf " + args[0]);
						created.add((Object[]) args[1]);
						yield array;
					}
					case "prepareStatement" -> statement();
					default -> null;
				});
		}

		private PreparedStatement statement()
		{
			return (PreparedStatement) Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
				new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> switch (method.getName())
				{
					case "setArray" ->
					{
						calls.add("setArray " + args[0] + (args[1] == array ? " created" : " other"));
						yield null;
					}
					case "setNull" ->
					{
						calls.add("setNull " + args[0] + " " + args[1]);
						yield null;
					}
					case "setObject" ->
					{
						calls.add("setObject " + args[0]);
						yield null;
					}
					case "executeQuery" -> noRows();
					default -> null;
				});
		}

		private static ResultSet noRows()
		{
			return (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class<?>[] {ResultSet.class},
				(proxy, method, args) -> method.getName().equals("next") ? false : null);
		}
	}

	private static Orders orders(String databaseType)
	{
		AM am = new TypedAM(databaseType);
		am.setDataSource("none");
		return new Orders(am);
	}

	@Test
	void postgresCreatesTheArrayOnTheConnectionThatRunsTheQuery()
	{
		Orders orders = orders("postgresql");
		FakeConnection bindTime = new FakeConnection();
		FakeConnection queryTime = new FakeConnection();
		orders.setBindVarArray("ids", "bigint[]", new long[] {3, 1, 2}, bindTime.connection());
		orders.executeQuery(queryTime.connection());

		assertEquals(List.of(), bindTime.calls, "nothing is created when the bind is set");
		assertEquals(List.of("createArrayOf bigint", "setArray 1 created"), queryTime.calls);
		assertArrayEquals(new Object[] {3L, 1L, 2L}, queryTime.created.get(0));
	}

	@Test
	void postgresTakesACollectionAndRunsAgainOnANewConnection()
	{
		Orders orders = orders("postgresql");
		orders.setBindVarArray("ids", "text", List.of("a", "b"), null);
		FakeConnection first = new FakeConnection();
		FakeConnection second = new FakeConnection();
		orders.executeQuery(first.connection());
		orders.executeQuery(second.connection());

		assertArrayEquals(new Object[] {"a", "b"}, first.created.get(0));
		assertEquals(List.of("createArrayOf text", "setArray 1 created"), second.calls);
	}

	@Test
	void postgresBindsANullArrayAsAnArray()
	{
		Orders orders = orders("postgresql");
		orders.setBindVarArray("ids", "bigint", null, null);
		FakeConnection query = new FakeConnection();
		orders.executeQuery(query.connection());
		assertEquals(List.of("setNull 1 " + Types.ARRAY), query.calls);
	}

	@Test
	void postgresRefusesAValueThatIsNotAnArray()
	{
		Orders orders = orders("postgresql");
		assertThrows(IllegalArgumentException.class, () -> orders.setBindVarArray("ids", "bigint", 5L, null));
	}

	@Test
	void mysqlReportsThatItHasNoArraysAndBindsNull()
	{
		Orders orders = orders("mysql");
		orders.setBindVarArray("ids", "bigint", new long[] {1}, null);
		List<String> messages = orders.getAM().getMessages();
		assertEquals(1, messages.size(), messages.toString());
		assertTrue(messages.get(0).contains("a MySQL database has no array type"), messages.get(0));

		FakeConnection query = new FakeConnection();
		orders.executeQuery(query.connection());
		assertEquals(List.of("setNull 1 " + Types.VARCHAR), query.calls);
	}

	@Test
	void anObjectArrayIsUsedAsItIs()
	{
		Long[] ids = {1L, 2L};
		assertSame(ids, View.arrayElements(ids));
	}
}
