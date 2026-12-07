package com.distantmelody.framework.skylin.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Timestamp;

import org.junit.jupiter.api.Test;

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
}
