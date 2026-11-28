package org.scrivo.highlight;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.scrivo.highlight.languages.Registry;

class HighlighterTest {

	@BeforeEach
	void setUp() {
		Highlighter.clearAllLanguages();
	}

	@AfterAll
	static void tearDown() {
		Highlighter.clearAllLanguages();
		Highlighter.registerAllLanguages();
	}

	@Test
	void unknownLanguageThrowsException() {
		var hl = new Highlighter();

		Assertions.assertThrows(IllegalArgumentException.class,
				() -> hl.highlight("blah++", "als blurp eq z dan zeg 'flipper'"));
	}

	@Test
	void listLanguagesWithoutAliases() {
		new Highlighter();

		Assertions.assertEquals(Registry.LANGUAGES.size(), Highlighter.listRegisteredLanguages().size());
	}

	@Test
	void listLanguagesWithAliases() {
		new Highlighter();

		var languages = Highlighter.listRegisteredLanguages(true);
		Assertions.assertTrue(languages.size() > Registry.LANGUAGES.size());

		// Verify some common aliases/names are present.
		Assertions.assertTrue(languages.contains("yaml"));
		Assertions.assertTrue(languages.contains("yml"));
		Assertions.assertTrue(languages.contains("c++"));
		Assertions.assertTrue(languages.contains("cpp"));
	}

	private static List<String> expectedAliases(String id) {
		List<String> aliases = new ArrayList<>(new Language(id, Registry.LANGUAGES.get(id).get(), null).getAliases());
		aliases.add(id);
		Collections.sort(aliases);
		return aliases;
	}

	private static List<String> sorted(List<String> list) {
		List<String> result = new ArrayList<>(list);
		Collections.sort(result);
		return result;
	}

	@Test
	void getAliasesForLanguageWhenUsingMainLanguageName() {
		var hl = new Highlighter();

		Assertions.assertEquals(HighlighterTest.expectedAliases("php"),
				HighlighterTest.sorted(hl.getAliasesForLanguage("php")));
	}

	@Test
	void getAliasesForLanguageWhenLanguageHasNoAliases() {
		var hl = new Highlighter();

		Assertions.assertEquals(List.of("ada"), hl.getAliasesForLanguage("ada"));
	}

	@Test
	void getAliasesForLanguageWhenUsingLanguageAlias() {
		var hl = new Highlighter();

		Assertions.assertEquals(HighlighterTest.expectedAliases("php"),
				HighlighterTest.sorted(hl.getAliasesForLanguage("php3")));
	}

	@Test
	void getAliasesForLanguageRaisesExceptionForNonExistingLanguage() {
		var hl = new Highlighter();

		Assertions.assertThrows(IllegalArgumentException.class, () -> hl.getAliasesForLanguage("blah+"));
	}

	/**
	 * When a match is ignored and the rules after it don't match anymore,
	 * highlighting continues after the ignored match (highlight.js 10.2.0, #2649).
	 */
	@Test
	void resumeScanWhenAMatchIsIgnored() {
		var hl = new Highlighter();

		Assertions.assertEquals("ImmutablePair.of(Stuff.class, <span class=\"hljs-string\">&quot;bar&quot;</span>)",
				hl.highlight("java", "ImmutablePair.of(Stuff.class, \"bar\")").getValue());
	}

	/**
	 * When a match is ignored, the scan resumes at the same position for the rules
	 * after it, but must not skip ahead past later matches of the rules before it
	 * (highlight.js 10.2.1, #2678).
	 */
	@Test
	void resumeScanDoesNotSkipAheadTooFar() {
		var hl = new Highlighter();
		hl.disableSafeMode();

		Assertions.assertEquals(
				"ImmutablePair.of(Stuff.class, <span class=\"hljs-string\">&quot;bar&quot;</span>);\n"
						+ "<span class=\"hljs-number\">23</span>",
				hl.highlight("java", "ImmutablePair.of(Stuff.class, \"bar\");\n23").getValue());
	}

	/**
	 * Names of JavaScript object properties are no languages (highlight.js 10.1.2,
	 * #2636).
	 */
	@Test
	void getLanguageDoesNotReturnObjectProperties() {
		new Highlighter();

		Assertions.assertNull(Highlighter.getLanguage("constructor"));
		Assertions.assertNull(Highlighter.getLanguage("__proto__"));
		Assertions.assertNull(Highlighter.getLanguage("hasOwnProperty"));
	}

	/**
	 * Keywords of a class that starts with _ count for relevance, but are not
	 * highlighted (highlight.js 10.7.0).
	 */
	@Test
	void relevanceOnlyKeywords() {
		Highlighter.registerLanguage("relevance-hints",
				hljs -> new Mode().keywords(Js.map("keyword", "while", "_hints", "foo bar")), true);
		var hl = new Highlighter();

		var result = hl.highlight("relevance-hints", "while foo bar");
		Assertions.assertEquals("<span class=\"hljs-keyword\">while</span> foo bar", result.getValue());
		Assertions.assertEquals(3, result.getRelevance());
	}

	/** highlight.js 10.7.0 */
	@Test
	void unregisterLanguage() {
		Highlighter.registerLanguage("to-remove", hljs -> new Mode().aliases("remove-me"), true);
		Assertions.assertNotNull(Highlighter.getLanguage("remove-me"));

		Highlighter.unregisterLanguage("to-remove");
		Assertions.assertNull(Highlighter.getLanguage("to-remove"));
		Assertions.assertNull(Highlighter.getLanguage("remove-me"));
		Assertions.assertFalse(Highlighter.listRegisteredLanguages().contains("to-remove"));
	}

	/**
	 * Aliases are case insensitive, also of registered languages (highlight.js
	 * 10.7.0).
	 */
	@Test
	void aliasesAreCaseInsensitive() {
		Highlighter.registerLanguage("case-alias", hljs -> new Mode().aliases("CaseAlias"), true);

		Assertions.assertNotNull(Highlighter.getLanguage("casealias"));
		Assertions.assertNotNull(Highlighter.getLanguage("CASEALIAS"));
	}

	@Test
	void registerAliases() {
		var hl = new Highlighter();
		Highlighter.registerAliases(List.of("my-js", "MyScript"), "javascript");
		Highlighter.registerAliases("my-py", "python");

		Assertions.assertEquals("javascript", hl.highlight("my-js", "var a").getLanguage());
		Assertions.assertEquals("javascript", hl.highlight("myscript", "var a").getLanguage());
		Assertions.assertEquals("python", hl.highlight("my-py", "def a").getLanguage());
	}

	@Test
	void loadAllLanguagesByDefault() {
		new Highlighter();

		Assertions.assertEquals(Registry.LANGUAGES.size(), Highlighter.listBundledLanguages().size());
		Assertions.assertEquals(Registry.LANGUAGES.size(), Highlighter.listRegisteredLanguages().size());
	}

	@Test
	void loadNoLanguagesInConstructor() {
		new Highlighter(false);

		Assertions.assertEquals(0, Highlighter.listRegisteredLanguages().size());
	}

	@Test
	void loadOneLanguageManually() {
		Highlighter.registerLanguage("1c", Registry.LANGUAGES.get("1c").get());

		new Highlighter(false);

		Assertions.assertEquals(List.of("1c"), Highlighter.listRegisteredLanguages());
	}

	@Test
	void languageNamesAreCaseInsensitive() {
		var hl = new Highlighter();

		Assertions.assertEquals("javascript", hl.highlight("JavaScript", "var a;").getLanguage());
	}

	@Test
	void resultLanguageIsTheLanguageIdForAnAlias() {
		var hl = new Highlighter();

		Assertions.assertEquals("javascript", hl.highlight("js", "var a;").getLanguage());
	}

	@Test
	void classPrefix() {
		var hl = new Highlighter();
		hl.setClassPrefix("x-");

		Assertions.assertEquals("<span class=\"x-keyword\">var</span> a;",
				hl.highlight("javascript", "var a;").getValue());
	}

	@Test
	void htmlIsEscaped() {
		var hl = new Highlighter();

		// like highlight.js (since 10.1.0), quotes are escaped as well
		Assertions.assertEquals("a &lt; b &amp;&amp; c &gt; &quot; &#x27;",
				hl.highlight("plaintext", "a < b && c > \" '").getValue());
	}

	@Test
	void illegalLexemes() {
		var hl = new Highlighter();

		// a newline is illegal in a JSON string
		var result = hl.highlight("json", "{\"a\nb\": 1}", false);
		Assertions.assertTrue(result.isIllegal());
		Assertions.assertEquals(0, result.getRelevance());
		Assertions.assertEquals("{&quot;a\nb&quot;: 1}", result.getValue());

		Assertions.assertFalse(hl.highlight("json", "{\"a\nb\": 1}", true).isIllegal());
	}

	@Test
	void autoDetectionWithLanguageSubset() {
		var hl = new Highlighter();

		var result = hl.highlightAuto("<?php echo 'hello'; ?>", List.of("php", "ruby"));
		Assertions.assertEquals("php", result.getLanguage());
		Assertions.assertNotNull(result.getSecondBest());
	}

	@Test
	void autoDetectionWithoutMatch() {
		var hl = new Highlighter();

		var result = hl.highlightAuto("", List.of("php", "ruby"));
		Assertions.assertEquals("", result.getLanguage());
		Assertions.assertEquals("", result.getValue());
		// like highlight.js (since 10.4.0), the second best is the next result, here a
		// tie
		Assertions.assertEquals("php", result.getSecondBest().getLanguage());
		Assertions.assertEquals(0, result.getSecondBest().getRelevance());
	}

	/**
	 * A tie in auto-detection is awarded to the base language (highlight.js
	 * 10.4.0).
	 */
	@Test
	void autoDetectionTieGoesToTheBaseLanguage() {
		Highlighter.registerLanguage("tie-base", hljs -> new Mode().keywords("tie"), true);
		Highlighter.registerLanguage("tie-superset", hljs -> new Mode().keywords("tie").supersetOf("tie-base"), true);
		var hl = new Highlighter();

		var result = hl.highlightAuto("tie", List.of("tie-superset", "tie-base"));
		Assertions.assertEquals("tie-base", result.getLanguage());
		Assertions.assertEquals("tie-superset", result.getSecondBest().getLanguage());
	}

	@Test
	void highlighterCanBeSharedBetweenThreads() throws Exception {
		var hl = new Highlighter();
		var code = TestData.read("special/sublanguages.txt");
		var expected = TestData.read("special/sublanguages.expect.txt");

		var executor = Executors.newFixedThreadPool(8);
		try {
			List<Future<String>> results = new ArrayList<>();
			for (var i = 0; i < 64; i++) {
				results.add(executor.submit(() -> hl.highlight("xml", code).getValue()));
			}
			for (Future<String> result : results) {
				Assertions.assertEquals(expected, result.get());
			}
		} finally {
			executor.shutdown();
		}
	}
}
