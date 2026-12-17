package com.distantmelody.framework.skylin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.distantmelody.framework.skylin.bridge.ByteReader;

/**
 * {@link AM#resultLength(ByteReader)} reads the length BackendEval.php writes before the result, and refuses an answer
 * that does not have it, such as the error page of a status of 400 or more.
 */
class AMBackendEvalTest
{
	private static ByteReader answer(String text)
	{
		return new ByteReader(text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void theLengthOfTheResultIsRead()
	{
		ByteReader answer = answer("5,s:abcmessages");
		assertEquals(5, AM.resultLength(answer));
		assertEquals("s:abcmessages", answer.string());
		assertEquals(0, AM.resultLength(answer("0,")));
	}

	@Test
	void anAnswerWithoutTheLengthFails()
	{
		for (String text : new String[] {"", "Forbidden", "<br />\n<b>Fatal error</b>: Uncaught Error, in BackendEval.php",
			"-1,x", "1x,abc", "12345678901,x", "9,short"})
		{
			IllegalStateException e = assertThrows(IllegalStateException.class, () -> AM.resultLength(answer(text)), text);
			assertEquals("BackendEval.php did not answer with a result", e.getMessage());
		}
	}
}
