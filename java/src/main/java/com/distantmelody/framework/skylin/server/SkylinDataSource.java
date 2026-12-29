package com.distantmelody.framework.skylin.server;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Hashtable;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Logger;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

public class SkylinDataSource implements DataSource{

	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SkylinDataSource.class);

	String name;
	String host;
	int port;
	String dbName;
	String username;
	String password;
	final String type;
	
	ConcurrentLinkedQueue<SkylinConnection> pool = new ConcurrentLinkedQueue<SkylinConnection>();
	/** Every open connection, in the pool or in use; its length is the size of the pool. Requests and DatabaseConnector change it. */
	final List<SkylinConnection> allConnections = Collections.synchronizedList(new ArrayList<SkylinConnection>());
	private volatile List<SkylinConnection> allConnectionsSnapShot = new ArrayList<SkylinConnection>();
	
	/** DatabaseConnector's thread reads the sizes, which can be changed while it runs. */
	volatile int maxSize;
	volatile int minSize;
	
	DatabaseConnector connector;
	
	/**
	 * Creates the pool, which starts to open its connections at once: DatabaseConnector's thread reads the settings from
	 * here on, so all of them are given here. {@code type} is oracle, mysql or postgresql; null is oracle.
	 */
	public SkylinDataSource(String name,String host, int port,String dbName, String username, String password, int min, int max, String type)
	{
		this.name = name;
		this.host = host;
		this.port = port;
		this.dbName = dbName;
		this.username = username;
		this.password= password;
		this.minSize = min;
		this.maxSize = max;
		this.type = type == null ? "oracle" : type;
		try 
		{
			new InitialContext().bind("java:comp/env/jdbc/"+name, this);
		} 
		catch (NamingException e)
		{
			LOG.error("Could not bind datasource {} into JNDI", name, e);
		}
		connector = new DatabaseConnector(this);
		
	}
	
	@Override
	public PrintWriter getLogWriter() throws SQLException {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public int getLoginTimeout() throws SQLException {
		// TODO Auto-generated method stub
		return 0;
	}

	@Override
	public void setLogWriter(PrintWriter arg0) throws SQLException {
		// TODO Auto-generated method stub
		
	}

	@Override
	public void setLoginTimeout(int arg0) throws SQLException {
		// TODO Auto-generated method stub
		
	}

	@Override
	public boolean isWrapperFor(Class<?> arg0) throws SQLException {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public <T> T unwrap(Class<T> arg0) throws SQLException {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Connection getConnection() throws SQLException {
		// TODO Auto-generated method stub
		SkylinConnection ret = null;
		outer:
		while (true)
		{
			ret = pool.poll();
			if (ret != null)
			{
				try
				{
					ret.inPool = false;
					if (!ret.isValid(10))
					{
						try{ret.kill();}catch (Exception e){};
						continue outer;
					}
					ret.inUseSince = System.currentTimeMillis();
					ret.requesterStackTrace = Thread.currentThread().getStackTrace();
					return ret;
				}
				catch (SQLException e)
				{
					try{ret.kill();}catch (Exception e2){};
					continue outer;
				}
			}
			else
			{
				LOG.warn("Datasource " + name + " is out of available connections. Thread is being blocked.");
				try{Thread.sleep(5000);}catch (InterruptedException e){e.printStackTrace();}
			}
		}
	}

	@Override
	public Connection getConnection(String username, String password)
			throws SQLException {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Logger getParentLogger() throws SQLFeatureNotSupportedException {
		// TODO Auto-generated method stub
		return null;
	}

	public void setMinConnections(int min) {
		minSize = min;
	}

	public void setMaxConnections(int max) {
		maxSize = max;
	}
	
	public List<SkylinConnection> getAllConnectionsSnapShot()
	{
		return new ArrayList<SkylinConnection>(allConnectionsSnapShot);
	}

	public int getCurrentSize()
	{
		return allConnections.size();
	}

	public void createConnectionSnapShot() {
		allConnectionsSnapShot = new ArrayList<SkylinConnection>(allConnections);
	}
	
	public String getName()
	{
		return name;
	}

	public String getType() {
		return type;
	}
}
