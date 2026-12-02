package com.distantmelody.framework.skylin.bridge;

import java.util.Calendar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.distantmelody.framework.skylin.server.Server;

public class ContinuousLogic implements  Runnable {
	private static final Logger LOG = LoggerFactory.getLogger(ContinuousLogic.class);

    Thread thread;
	boolean running = true;

	long shutdownAt = Long.MAX_VALUE;

    public ContinuousLogic() 
    {
    	if (Server.frameworkParams.get("SHUTDOWN_DAILY") != null)
    	{
    		LOG.info("Minutes until scheduled shutdown: " + (timeTilShutdown()/1000/60));
    		shutdownAt = System.currentTimeMillis() + timeTilShutdown();
    	}
		LOG.info("Sessions end after {} minutes without use; at most {} sessions",
			Long.valueOf(SessionExpiry.timeoutMillis() / 60_000), Integer.valueOf(SessionExpiry.maxSessions()));
        thread = new Thread(this);
        thread.start();
    }
    
	public void run()
	{
		int c = 0;
		int sweep = 0;
		while (running)
		{
			if (c==10)c=0;
			if (++sweep >= 60)
			{
				sweep = 0;
				try
				{
					SessionExpiry.sweep();
				}
				catch (RuntimeException e)
				{
					LOG.error("Could not end the unused sessions", e);
				}
			}
			for (BridgeSession session:BridgeSession.sessions.values())
			{
				session.updateActiveAMs();
				session.cleanExposedBlobs();
				if (c==0)
				{
					session.webSocketPing();
				}
			}
			c++;
			if (System.currentTimeMillis() > shutdownAt) 
			{
				LOG.info("Scheduled shutdown");
				System.exit(0);
			};
			try {Thread.sleep(1000);} catch (InterruptedException e) {e.printStackTrace();}
		}
	}
	
	public static long timeTilShutdown()
	{
		long timeTilShutdown = -1;
		int inc = 24;
		int c = 0;
		while (timeTilShutdown <= 0)
		{
			c+=inc;
			timeTilShutdown = timeTil(c);
		}
		return timeTilShutdown;
	}
	
	public static long timeTil(int h)
	{
		Calendar c = Calendar.getInstance();
	    c.set(Calendar.HOUR_OF_DAY, h);
	    c.set(Calendar.MINUTE, 0);
	    c.set(Calendar.SECOND, 0);
	    c.set(Calendar.MILLISECOND, 0);

	    return  c.getTimeInMillis() - System.currentTimeMillis();
	}
}