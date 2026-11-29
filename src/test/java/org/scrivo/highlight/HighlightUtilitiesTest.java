package org.scrivo.highlight;

import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HighlightUtilitiesTest {

	private final Highlighter hl = new Highlighter();

	@Test
	void getAvailableStyleSheets() {
		var results = HighlightUtilities.getAvailableStyleSheets();

		Assertions.assertFalse(results.isEmpty());
		Assertions.assertTrue(results.contains("default"));
		// the themes in a folder are named after their path, like in highlight.js
		// (11.0.0)
		Assertions.assertTrue(results.contains("base16/monokai"));
		for (String result : results) {
			Assertions.assertTrue(result.matches("(base16/)?[\\w.-]+"), result);
			Assertions.assertFalse(result.endsWith(".css"));
			HighlightUtilities.getStyleSheetUrl(result);
		}
	}

	@Test
	void getStyleSheetExists() {
		var yesExt = HighlightUtilities.getStyleSheet("a11y-dark.css");
		var noExt = HighlightUtilities.getStyleSheet("a11y-dark");

		Assertions.assertFalse(yesExt.isEmpty());
		Assertions.assertEquals(yesExt, noExt);
	}

	@Test
	void getStyleSheetNotExists() {
		Assertions.assertThrows(IllegalArgumentException.class,
				() -> HighlightUtilities.getStyleSheet("strawberry.png"));
	}

	@Test
	void splitCodeIntoArrayMultilineComment() {
		var raw = """
				/**
				 * Hello World
				 *
				 * @api
				 * @since 1.0.0
				 * @param string $str Some string parameter
				 */""";
		var value = this.hl.highlight("php", raw).getValue();

		var cleanSplit = HighlightUtilities.splitCodeIntoArray(value);
		List<String> dumbSplit = List.of(value.split("\\R"));

		Assertions.assertEquals(1, value.split("hljs-comment", -1).length - 1);
		Assertions.assertEquals(cleanSplit.size(), String.join("\n", cleanSplit).split("hljs-comment", -1).length - 1);
		Assertions.assertEquals(dumbSplit.size(), cleanSplit.size());
		Assertions.assertNotEquals(dumbSplit, cleanSplit);

		for (String line : cleanSplit) {
			Assertions.assertTrue(line.strip().startsWith("<span class=\"hljs-comment\">"));
			Assertions.assertTrue(line.strip().endsWith("</span>"));
		}
	}

	@Test
	void splitCodeIntoArrayEmojis() {
		var raw = """
				// ✅ ...
				$user = new \\stdClass();
				$isUserPending = $user->isStatus('pending');""";
		var split = HighlightUtilities.splitCodeIntoArray(this.hl.highlight("php", raw).getValue());

		Assertions.assertEquals(List.of("<span class=\"hljs-comment\">// ✅ ...</span>",
				"<span class=\"hljs-variable\">$user</span> = <span class=\"hljs-keyword\">new</span> \\<span class=\"hljs-built_in\">stdClass</span>();",
				"<span class=\"hljs-variable\">$isUserPending</span> = <span class=\"hljs-variable\">$user</span>-&gt;<span class=\"hljs-title function_ invoke__\">isStatus</span>(<span class=\"hljs-string\">&#x27;pending&#x27;</span>);"),
				split);
	}

	@ParameterizedTest
	@ValueSource(strings = { "public QuoteEntity(\n)", "public QuoteEntity(\r\n)" })
	void splitCodeIntoArrayDeeplyNestedSpans(String raw) {
		var split = HighlightUtilities.splitCodeIntoArray(this.hl.highlight("java", raw).getValue());

		Assertions.assertEquals(List.of(
				"<span class=\"hljs-keyword\">public</span> <span class=\"hljs-title function_\">QuoteEntity</span><span class=\"hljs-params\">(</span>",
				"<span class=\"hljs-params\">)</span>"), split);
	}

	@Test
	void splitCodeIntoArrayXmlWithAttributesOnNewLines() {
		var raw = """
				<?xml version="1.0" encoding="utf-8" ?>
				               <tag a="t"
				                        b="t">
				                 </tag>""";
		var split = HighlightUtilities.splitCodeIntoArray(this.hl.highlight("xml", raw).getValue());

		Assertions.assertEquals(List.of(
				"<span class=\"hljs-meta\">&lt;?xml version=<span class=\"hljs-string\">&quot;1.0&quot;</span> encoding=<span class=\"hljs-string\">&quot;utf-8&quot;</span> ?&gt;</span>",
				"               <span class=\"hljs-tag\">&lt;<span class=\"hljs-name\">tag</span> <span class=\"hljs-attr\">a</span>=<span class=\"hljs-string\">&quot;t&quot;</span></span>",
				"<span class=\"hljs-tag\">                        <span class=\"hljs-attr\">b</span>=<span class=\"hljs-string\">&quot;t&quot;</span>&gt;</span>",
				"                 <span class=\"hljs-tag\">&lt;/<span class=\"hljs-name\">tag</span>&gt;</span>"),
				split);
	}

	@Test
	void splitCodeIntoArrayXmlWithAttributesSpanningMultipleLines() {
		var raw = """
				<?xml version="1.0" encoding="utf-8" ?>
				<nlog xmlns="http://www.nlog-project.org/schemas/NLog.xsd"
				      xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
				      xsi:schemaLocation="http://www.nlog-project.org/schemas/NLog.xsd NLog.xsd"
				      autoReload="true">
				</nlog>""";
		var split = HighlightUtilities.splitCodeIntoArray(this.hl.highlight("xml", raw).getValue());

		Assertions.assertEquals(List.of(
				"<span class=\"hljs-meta\">&lt;?xml version=<span class=\"hljs-string\">&quot;1.0&quot;</span> encoding=<span class=\"hljs-string\">&quot;utf-8&quot;</span> ?&gt;</span>",
				"<span class=\"hljs-tag\">&lt;<span class=\"hljs-name\">nlog</span> <span class=\"hljs-attr\">xmlns</span>=<span class=\"hljs-string\">&quot;http://www.nlog-project.org/schemas/NLog.xsd&quot;</span></span>",
				"<span class=\"hljs-tag\">      <span class=\"hljs-attr\">xmlns:xsi</span>=<span class=\"hljs-string\">&quot;http://www.w3.org/2001/XMLSchema-instance&quot;</span></span>",
				"<span class=\"hljs-tag\">      <span class=\"hljs-attr\">xsi:schemaLocation</span>=<span class=\"hljs-string\">&quot;http://www.nlog-project.org/schemas/NLog.xsd NLog.xsd&quot;</span></span>",
				"<span class=\"hljs-tag\">      <span class=\"hljs-attr\">autoReload</span>=<span class=\"hljs-string\">&quot;true&quot;</span>&gt;</span>",
				"<span class=\"hljs-tag\">&lt;/<span class=\"hljs-name\">nlog</span>&gt;</span>"), split);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "\t", "  " })
	void splitCodeIntoArrayEmptyString(String string) {
		Assertions.assertEquals(List.of(), HighlightUtilities.splitCodeIntoArray(string));
	}

	@Test
	void getThemeBackgroundColorSingleColor() {
		Assertions.assertArrayEquals(new int[] { 40, 44, 52 },
				HighlightUtilities.getThemeBackgroundColor("atom-one-dark"));
	}

	@Test
	void getThemeBackgroundColorColorWithBgImage() {
		Assertions.assertArrayEquals(new int[] { 183, 166, 142 },
				HighlightUtilities.getThemeBackgroundColor("brown-paper"));
	}

	@Test
	void getThemeBackgroundColorNamedColor() {
		Assertions.assertArrayEquals(new int[] { 0, 0, 0 },
				HighlightUtilities.getThemeBackgroundColor("tomorrow-night-bright.css"));
	}

	@Test
	void getLanguageDefinition() {
		Assertions.assertEquals("org.scrivo.highlight.languages.OneC",
				HighlightUtilities.getLanguageDefinition("1c").getClass().getName());
		Assertions.assertThrows(IllegalArgumentException.class, () -> HighlightUtilities.getLanguageDefinition("blah"));
	}
}
