package com.distantmelody.framework.skylin.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.sql.Timestamp;

import org.junit.jupiter.api.Test;

import com.distantmelody.framework.skylin.server.Server;
import com.distantmelody.framework.skylin.server.SkylinServletContext;
import com.distantmelody.library.json.J;

class UtilTest
{
	@Test
	void dateTimeWithMinutes()
	{
		assertEquals(Timestamp.valueOf("2026-12-07 12:05:00"), Util.stringToDateTime("07-Dec-2026 12:05", 0));
		assertEquals(Timestamp.valueOf("2026-12-07 09:05:00"), Util.stringToDateTime(" 7 dec 26 9:05 ", 0));
		assertEquals(Timestamp.valueOf("2026-12-07 23:59:00"), Util.stringToDateTime("07-12-2026T23:59", 0));
	}

	@Test
	void dateTimeWithSeconds()
	{
		assertEquals(Timestamp.valueOf("2026-12-05 23:59:59"), Util.stringToDateTime("05-Dec-2026 23:59:59", 1));
		assertEquals(Timestamp.valueOf("2026-12-05 23:59:00"), Util.stringToDateTime("05-Dec-2026 23:59", 1));
	}

	@Test
	void dateWithoutTimeIsMidnight()
	{
		assertEquals(Timestamp.valueOf("2026-12-07 00:00:00"), Util.stringToDateTime("07-Dec-2026", 0));
		assertEquals(Timestamp.valueOf("2026-12-07 00:00:00"), Util.stringToDateTime("07-Dec-2026", 1));
	}

	@Test
	void invalidValues()
	{
		assertNull(Util.stringToDateTime("05-Dec-2026 23:59:59", 0), "seconds need precision 1");
		assertNull(Util.stringToDateTime("05-Dec-2026 24:00", 0));
		assertNull(Util.stringToDateTime("05-Dec-2026 12:60", 0));
		assertNull(Util.stringToDateTime("05-Dec-2026 12:00:60", 1));
		assertNull(Util.stringToDateTime("05-Dec-2026 12:5", 0));
		assertNull(Util.stringToDateTime("Dec-2026 12:00", 0));
		assertNull(Util.stringToDateTime("12:00", 0));
		assertNull(Util.stringToDateTime("07-Dec-2026 12:00", 2), "milliseconds are not implemented");
		assertNull(Util.stringToDateTime(null, 0));
	}

	@Test
	void customParams()
	{
		J config = J.M("key", "value");
		Server.customParams.put("UTIL_TEST_TEXT", "text");
		Server.customParams.put("UTIL_TEST_J", config);
		try
		{
			assertEquals("text", Util.getCustomParam("UTIL_TEST_TEXT"));
			assertSame(config, Util.getCustomParamJ("UTIL_TEST_J"));
			assertNull(Util.getCustomParam("UTIL_TEST_MISSING"));
			assertNull(Util.getCustomParam(null), "a null name reads as missing, as it did with a HashMap");
			assertNull(Util.getCustomParamJ(null));

			SkylinServletContext context = new SkylinServletContext();
			context.params = Server.customParams;
			assertEquals("text", context.getInitParameter("UTIL_TEST_TEXT"));
			assertNull(context.getInitParameter("UTIL_TEST_J"), "init parameters are strings only");
			assertNull(context.getInitParameter(null));
		}
		finally
		{
			Server.customParams.remove("UTIL_TEST_TEXT");
			Server.customParams.remove("UTIL_TEST_J");
		}
	}
}
