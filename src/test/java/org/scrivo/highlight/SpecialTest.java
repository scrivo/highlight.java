package org.scrivo.highlight;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SpecialTest {

	private static String code(String name) {
		return TestData.read("special/" + name + ".txt");
	}

	private static String expected(String name) {
		return TestData.read("special/" + name + ".expect.txt");
	}

	@Test
	void tabReplace() {
		var hl = new Highlighter();
		hl.setTabReplace("    ");

		Assertions.assertEquals(SpecialTest.expected("tabreplace"),
				hl.highlight("python", SpecialTest.code("tabreplace")).getValue());
	}

	@Test
	void languageAlias() {
		var hl = new Highlighter();

		Assertions.assertEquals(SpecialTest.expected("languagealias"),
				hl.highlight("js", SpecialTest.code("languagealias")).getValue());
	}

	@Test
	void subLanguage() {
		var hl = new Highlighter();

		Assertions.assertEquals(SpecialTest.expected("sublanguages"),
				hl.highlight("xml", SpecialTest.code("sublanguages")).getValue());
	}

	@Test
	void windowsCrlf() {
		var hl = new Highlighter();

		Assertions.assertEquals(SpecialTest.expected("line-endings.crlf"),
				hl.highlight("js", SpecialTest.code("line-endings.crlf")).getValue());
	}

}
