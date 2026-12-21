package com.distantmelody.framework.skylin;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.math.BigDecimal;
import java.sql.Timestamp;

import org.junit.jupiter.api.Test;

/**
 * A Checkbox that sets no values of its own writes true and false on a Boolean column, 1 and 0 on a number column, and
 * Y and N on any other column, on a column the view does not have, without a column and without a row.
 */
class ViewRowCheckboxValuesTest
{
	static class Flags extends View
	{
		Flags(AM am)
		{
			super(am);
			setColumnNames("code", "count", "active", "since");
			setColumnTypes(String.class, BigDecimal.class, Boolean.class, Timestamp.class);
		}
	}

	@Test
	void theValuesFollowTheColumnType()
	{
		AM am = new AM();
		Flags flags = new Flags(am);
		am.setDataSource("none");
		ViewRow row = flags.newRow();

		assertArrayEquals(new Object[] {true, false}, row.getCheckboxValues("active"));
		assertArrayEquals(new Object[] {1, 0}, row.getCheckboxValues("count"));
		assertArrayEquals(new Object[] {"Y", "N"}, row.getCheckboxValues("code"));
		assertArrayEquals(new Object[] {"Y", "N"}, row.getCheckboxValues("since"));
		assertArrayEquals(new Object[] {"Y", "N"}, row.getCheckboxValues("missing"));
		assertArrayEquals(new Object[] {"Y", "N"}, row.getCheckboxValues(null));
		assertArrayEquals(new Object[] {"Y", "N"}, new NullViewRow().getCheckboxValues("active"));
	}
}
