package com.distantmelody.framework.skylin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.sql.Timestamp;

import org.junit.jupiter.api.Test;

import com.distantmelody.framework.skylin.lov.Lov;

/**
 * A number column takes numbers and any other column text, whether a field asks its row or a filter of a search LOV asks
 * the list, which may have no rows yet.
 */
class ViewHtmlInputTypeTest
{
	static class Cities extends Lov
	{
		Cities(AM am)
		{
			super(am);
			setColumnNames("cityId", "city", "since");
			setColumnTypes(BigDecimal.class, String.class, Timestamp.class);
		}
	}

	@Test
	void theInputTypeFollowsTheColumnType()
	{
		AM am = new AM();
		Cities cities = new Cities(am);
		am.setDataSource("none");

		assertEquals("number", cities.getHtmlInputType("cityId"));
		assertEquals("text", cities.getHtmlInputType("city"));
		assertEquals("text", cities.getHtmlInputType("since"));
		assertEquals("text", cities.getHtmlInputType("missing"));
		assertEquals("text", cities.getHtmlInputType(null));

		ViewRow row = cities.newRow();
		assertEquals("number", row.getHtmlInputType("cityId"));
		assertEquals("text", row.getHtmlInputType("city"));
		assertEquals("text", row.getHtmlInputType("missing"));
		assertEquals("text", row.getHtmlInputType(null));
		assertEquals("text", new NullViewRow().getHtmlInputType("cityId"));
	}
}
