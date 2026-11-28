package org.scrivo.highlight.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

class HtmlTest {

	@Test
	void escape() {
		assertEquals("&lt;a href=&quot;x&quot; title=&#39;y&#39;&gt;&amp;&lt;/a&gt;",
				Html.escape("<a href=\"x\" title='y'>&</a>"));
		assertEquals("plain text", Html.escape("plain text"));
	}

	@Test
	void fill() {
		assertEquals("<b>1</b> and 2", Html.fill("<b>{a}</b> and {b}", Map.of("a", "1", "b", "2")));
		assertEquals("x x", Html.fill("{a} {a}", Map.of("a", "x")));
	}

	@Test
	void valuesAreNotFilledInAgain() {
		assertEquals("[{b}] [B]", Html.fill("[{a}] [{b}]", Map.of("a", "{b}", "b", "B")));
	}

	@Test
	void unknownPlaceholdersAndBracesStay() {
		assertEquals("{unknown} body { margin: 0; } if (a) {b();}",
				Html.fill("{unknown} body { margin: 0; } if (a) {b();}", Map.of()));
	}

	@Test
	void dollarsAndBackslashesInValues() {
		assertEquals("cost: $1 \\n", Html.fill("cost: {v}", Map.of("v", "$1 \\n")));
	}
}
