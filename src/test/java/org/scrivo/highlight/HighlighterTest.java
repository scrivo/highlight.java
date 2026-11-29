package org.scrivo.highlight;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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

		Assertions.assertEquals(HighlighterTest.expectedAliases("javascript"),
				HighlighterTest.sorted(hl.getAliasesForLanguage("javascript")));
	}

	@Test
	void getAliasesForLanguageWhenLanguageHasNoAliases() {
		var hl = new Highlighter();

		Assertions.assertEquals(List.of("ada"), hl.getAliasesForLanguage("ada"));
	}

	@Test
	void getAliasesForLanguageWhenUsingLanguageAlias() {
		var hl = new Highlighter();

		Assertions.assertEquals(HighlighterTest.expectedAliases("javascript"),
				HighlighterTest.sorted(hl.getAliasesForLanguage("js")));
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

	/**
	 * A begin of several regexes, with a scope for some of them
	 * (test/api/multiClassMatch.js, highlight.js 11.0.0).
	 */
	private static void registerMultiClassLanguage() {
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(
						new Mode().begin(List.of("a", "b", "c")).className(Map.of(1, "a", 3, "c"))
								.contains(new Mode().match("def").className("def")),
						new Mode().className("carrot").begin("\\^\\^\\^").end("\\^\\^\\^")
								.contains(new Mode().begin(List.of("a", "b", "c")).className(Map.of(1, "a", 3, "c"))),
						new Mode().match(List.of("((func))", "\\(\\)", "{.*}"))
								.className(Map.of(1, "keyword", 2, "params", 3, "body"))),
				true);
	}

	@Test
	void multiClassMatchSupportsBegin() {
		HighlighterTest.registerMultiClassLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		var result = hl.highlight("test", "abcdef");
		Assertions.assertEquals("<span class=\"hljs-a\">a</span>b<span class=\"hljs-c\">c</span>"
				+ "<span class=\"hljs-def\">def</span>", result.getValue());
		Assertions.assertEquals(2, result.getRelevance());
	}

	/**
	 * A group that did not take part in the match does not end the scopes: the
	 * groups after it are still emitted (highlight.js 11.5.0).
	 */
	@Test
	void multiClassMatchPastAnUnmatchedGroup() {
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(new Mode().match(List.of("a", "(x)?b", "c")).scope(Map.of(1, "a", 3, "c"))),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-a\">a</span>b<span class=\"hljs-c\">c</span>",
				hl.highlight("test", "abc").getValue());
		Assertions.assertEquals("<span class=\"hljs-a\">a</span>xb<span class=\"hljs-c\">c</span>",
				hl.highlight("test", "axbc").getValue());
	}

	/**
	 * REGEXP_MODE is one mode, without an illegal newline: once a regex has begun
	 * it ends at its closing slash, even on a later line (highlight.js 11.9.0).
	 */
	@Test
	void regexpModeIsASingleMode() {
		Highlighter.registerLanguage("test", hljs -> new Mode().contains(hljs.REGEXP_MODE), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		var result = hl.highlight("test", "x = /a[/]\nb/g;", false);
		Assertions.assertFalse(result.isIllegal());
		Assertions.assertEquals("x = <span class=\"hljs-regexp\">/a[/]\nb/g</span>;", result.getValue());
		Assertions.assertEquals("3 / x", hl.highlight("test", "3 / x").getValue());
	}

	/**
	 * An illegal that matches the end of a line, when illegals are ignored, keeps
	 * the newline it skips (highlight.js 11.11.0).
	 */
	@Test
	void ignoredIllegalEndOfLineKeepsTheNewline() {
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(new Mode().scope("string").begin("\"").end("\"").illegal("$")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-string\">&quot;ab\ncd&quot;</span>;",
				hl.highlight("test", "\"ab\ncd\";", true).getValue());
	}

	/**
	 * A named capture group in an earlier joined rule is counted, so that the
	 * backreference in the following rule is renumbered correctly
	 * (test/parser/named-group-backreference.js, highlight.js 11.12.0).
	 */
	@Test
	void namedGroupBackreference() {
		Highlighter.registerLanguage("named-backref-test",
				hljs -> new Mode().contains(new Mode().begin("(?<n>@)\\w+"),
						new Mode().match("(\\w)\\1").scope("keyword")),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("he<span class=\"hljs-keyword\">ll</span>o",
				hl.highlight("named-backref-test", "hello").getValue());
	}

	@Test
	void multiClassMatchBasicFunctionality() {
		HighlighterTest.registerMultiClassLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		var result = hl.highlight("test", "func(){ test }");
		Assertions.assertEquals("<span class=\"hljs-keyword\">func</span><span class=\"hljs-params\">()</span>"
				+ "<span class=\"hljs-body\">{ test }</span>", result.getValue());
		Assertions.assertEquals(1, result.getRelevance());
	}

	@Test
	void multiClassMatchWorksInsideAClassifiedParentMode() {
		HighlighterTest.registerMultiClassLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"hljs-carrot\">^^^what "
						+ "<span class=\"hljs-a\">a</span>b<span class=\"hljs-c\">c</span> now^^^</span>",
				hl.highlight("test", "^^^what abc now^^^").getValue());
	}

	/**
	 * beginScope and endScope (test/parser/beginEndScope.js, highlight.js 11.0.0).
	 */
	private static void registerBeginEndScopeLanguage() {
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(
						new Mode().begin("xyz").end("123").scope("string").beginScope("red").endScope("green"),
						new Mode().begin("123").end(List.of("a", "((b))", "c", "d"))
								.endScope(Map.of(1, "apple", 2, "boy", 4, "delta")),
						new Mode().begin("dumb").end("luck").beginScope("red").endScope("green"),
						new Mode().begin("abc").beginScope("letters").contains(new Mode().match("def").scope("more"))),
				true);
	}

	@Test
	void endScopeSupportsMultiClass() {
		HighlighterTest.registerBeginEndScopeLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("123 <span class=\"hljs-apple\">a</span><span class=\"hljs-boy\">b</span>c"
				+ "<span class=\"hljs-delta\">d</span>", hl.highlight("test", "123 abcd").getValue());
	}

	@Test
	void beginAndEndScopeWithAnOuterScope() {
		HighlighterTest.registerBeginEndScopeLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"hljs-string\"><span class=\"hljs-red\">xyz</span> me "
						+ "<span class=\"hljs-green\">123</span></span>",
				hl.highlight("test", "xyz me 123").getValue());
	}

	@Test
	void textualBeginScopeAndEndScope() {
		HighlighterTest.registerBeginEndScopeLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-red\">dumb</span> really <span class=\"hljs-green\">luck</span>",
				hl.highlight("test", "dumb really luck").getValue());
	}

	@Test
	void textualBeginScope() {
		HighlighterTest.registerBeginEndScopeLanguage();
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-letters\">abc</span><span class=\"hljs-more\">def</span>",
				hl.highlight("test", "abcdef").getValue());
	}

	/**
	 * A keyword counts for relevance 7 times, no more
	 * (test/parser/max_keyword_hits.js, highlight.js 11.0.0).
	 */
	@Test
	void maxKeywordHits() {
		Highlighter.registerLanguage("test-language", hljs -> new Mode().keywords("bob suzy|2"), true);
		var hl = new Highlighter(false);

		Assertions.assertEquals(7,
				hl.highlight("test-language", "bob bob bob bob bob bob bob bob bob bob bob bob bob").getRelevance());
		Assertions.assertEquals(14,
				hl.highlight("test-language", "suzy suzy suzy suzy suzy suzy suzy suzy suzy suzy suzy suzy suzy")
						.getRelevance());
	}

	/**
	 * A scope with dots becomes several classes, the ones after the first with
	 * underscores (html_renderer.js, highlight.js 11.0.0).
	 */
	@Test
	void nestedScopes() {
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(new Mode().match("class").scope("title.class.inherited"),
						new Mode().match("def").scope("title.function")),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"hljs-title class_ inherited__\">class</span> "
						+ "<span class=\"hljs-title function_\">def</span>",
				hl.highlight("test", "class def").getValue());
	}

	/** The span of a sub-language has a language- class (highlight.js 11.0.0). */
	@Test
	void subLanguageSpan() {
		Highlighter.registerLanguage("xml", Registry.LANGUAGES.get("xml").get());
		Highlighter.registerLanguage("test",
				hljs -> new Mode().contains(new Mode().begin("\\[").end("\\]").subLanguage("xml")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"language-xml\">[<span class=\"hljs-tag\">&lt;<span class=\"hljs-name\">a</span>"
						+ "&gt;</span>]</span>",
				hl.highlight("test", "[<a>]").getValue());
	}
}
