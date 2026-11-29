package org.scrivo.highlight;

import java.time.Duration;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.scrivo.highlight.languages.Registry;

class LanguageDefinitionTest {

	@AfterAll
	static void tearDown() {
		Highlighter.clearAllLanguages();
		Highlighter.registerAllLanguages();
	}

	static Stream<String> bundledLanguages() {
		return Registry.LANGUAGES.keySet().stream();
	}

	@ParameterizedTest
	@MethodSource("bundledLanguages")
	void registryAliasesMatchDefinition(String id) throws ReflectiveOperationException {
		var definition = Registry.LANGUAGES.get(id).get();
		var language = new Language(id, definition, Highlighter::getLanguage);

		Assertions.assertEquals(language.getAliases(), Registry.ALIASES.get(id));
		Assertions.assertEquals(id, definition.getClass().getField("ID").get(null));
		Assertions.assertTrue(Registry.isBundled(id, definition));
	}

	@ParameterizedTest
	@MethodSource("bundledLanguages")
	void allRegularExpressionsCompile(String id) {
		var hl = new Highlighter();
		hl.disableSafeMode();
		// highlighting compiles the language
		hl.highlight(id, "");

		int[] count = { 0 };
		LanguageDefinitionTest.walk(Highlighter.getLanguage(id).getMode(), mode -> {
			Assertions.assertTrue(mode.compiled || mode.variants != null, "not compiled");
			for (Pattern p : new Pattern[] { mode.beginRe, mode.endRe, mode.illegalRe, mode.keywordPatternRe }) {
				if (p != null) {
					count[0]++;
				}
			}
		});
		Assertions.assertTrue(count[0] > 0);
	}

	@Test
	void registerCustomLanguageDefinition() {
		Highlighter.clearAllLanguages();
		Highlighter.registerLanguage("test",
				hljs -> new Mode().aliases("tst").keywords("hello").contains(hljs.QUOTE_STRING_MODE));
		var hl = new Highlighter(false);

		Assertions.assertEquals(
				"<span class=\"hljs-keyword\">hello</span> <span class=\"hljs-string\">&quot;world&quot;</span>",
				hl.highlight("tst", "hello \"world\"").getValue());
		Highlighter.registerAllLanguages();
	}

	/**
	 * A long line of plain words highlights in linear time: the run of type
	 * tokens in front of a function name is bounded
	 * (test/parser/function-declaration-backtracking.js, highlight.js 11.12.0).
	 * The budget is looser than the 1 second of highlight.js, for a cold JVM.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "c", "cpp", "arduino" })
	void functionDeclarationInLinearTime(String language) {
		// other tests may have unregistered the bundled languages
		Highlighter.registerAllLanguages();
		var attack = "a ".repeat(16 * 1024);
		var hl = new Highlighter();

		Assertions.assertTimeoutPreemptively(Duration.ofSeconds(5), () -> hl.highlight(language, attack, true));
	}

	@Test
	void functionTitleAfterManyTypeTokens() {
		Highlighter.registerAllLanguages();
		var declaration = "static const volatile unsigned long long int * const * restrict fn(void);";

		Assertions.assertTrue(new Highlighter().highlight("c", declaration).getValue()
				.contains("<span class=\"hljs-title function_\">fn</span>"));
	}

	/**
	 * An illegal rule that matches at the end of a line is a zero width match; when
	 * illegal matches are ignored the parser must skip it instead of looping
	 * forever (highlight.js 10.0.2, issue #2522).
	 */
	@Test
	void zeroWidthIllegalMatchDoesNotFreeze() {
		Highlighter.registerLanguage("zero-width-illegal",
				hljs -> new Mode().illegal("$").contains(new Mode().className("keyword").begin("foo")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		var result = Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10),
				() -> hl.highlight("zero-width-illegal", "foo bar\nfoo", true));

		// the character after the zero width match is skipped; since highlight.js
		// 11.11.0 a newline is kept in its place, but not for the match at the end of
		// the code (since 11.11.2)
		Assertions.assertEquals(
				"<span class=\"hljs-keyword\">foo</span> bar\n<span class=\"hljs-keyword\">foo</span>",
				result.getValue());
	}

	/**
	 * When an on:begin callback ignores a match, the rules after it are tried at
	 * the same position (highlight.js 10.1.0).
	 */
	@Test
	void onBeginCanIgnoreAMatch() {
		Highlighter.registerLanguage("ignore-match",
				hljs -> new Mode().contains(new Mode().className("keyword").begin("\\w+").onBegin((m, resp) -> {
					if ("skip".equals(m.lexeme())) {
						resp.ignoreMatch();
					}
				}), new Mode().className("string").begin("sk").end("ip")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-keyword\">a</span> <span class=\"hljs-string\">skip</span> "
				+ "<span class=\"hljs-keyword\">b</span>", hl.highlight("ignore-match", "a skip b").getValue());
	}

	@Test
	void endSameAsBegin() {
		Highlighter.registerLanguage("same-end",
				hljs -> new Mode().contains(
						hljs.END_SAME_AS_BEGIN(new Mode().className("string").begin("<<(\\w+)").end("(\\w+)>>"))),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		// the string only ends with the delimiter it began with
		Assertions.assertEquals("<span class=\"hljs-string\">&lt;&lt;A x B&gt;&gt; y A&gt;&gt;</span> z",
				hl.highlight("same-end", "<<A x B>> y A>> z").getValue());
	}

	@Test
	void shebangOnlyAtTheStart() {
		Highlighter.registerLanguage("shebang", hljs -> new Mode().contains(hljs.SHEBANG()), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-meta\">#!/bin/sh</span>\n#!/bin/sh",
				hl.highlight("shebang", "#!/bin/sh\n#!/bin/sh").getValue());
	}

	@Test
	void keywordPattern() {
		Highlighter.registerLanguage("keyword-pattern",
				hljs -> new Mode().keywords(Js.map("$pattern", "[a-z-]+", "keyword", "is-a")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-keyword\">is-a</span> is",
				hl.highlight("keyword-pattern", "is-a is").getValue());
	}

	/**
	 * classNameAliases renames the CSS classes of modes and keywords (highlight.js
	 * 10.4.0).
	 */
	@Test
	void classNameAliases() {
		Highlighter.registerLanguage("class-aliases",
				hljs -> new Mode().classNameAliases(Js.map("my-string", "string", "my-keyword", "keyword"))
						.keywords(Js.map("my-keyword", "if"))
						.contains(new Mode().className("my-string").begin("'").end("'")),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"hljs-keyword\">if</span> <span class=\"hljs-string\">&#x27;a&#x27;</span>",
				hl.highlight("class-aliases", "if 'a'").getValue());
	}

	/**
	 * match is a shorthand for a mode that only has a begin (highlight.js 10.5.0).
	 */
	@Test
	void matchIsShorthandForBegin() {
		Highlighter.registerLanguage("match", hljs -> new Mode().contains(new Mode().className("number").match("\\d+")),
				true);
		Highlighter.registerLanguage("match-and-begin",
				hljs -> new Mode().contains(new Mode().className("number").match("\\d+").begin("x")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("a <span class=\"hljs-number\">12</span>", hl.highlight("match", "a 12").getValue());
		Assertions.assertThrows(IllegalStateException.class, () -> hl.highlight("match-and-begin", "a 12"));
	}

	/**
	 * compilerExtensions of a language change its modes when it is compiled
	 * (highlight.js 10.5.0).
	 */
	@Test
	void compilerExtensions() {
		Highlighter.registerLanguage("extensions", hljs -> new Mode().compilerExtensions((mode, parent) -> {
			// a mode with a "word" becomes a keyword mode for that word
			if (mode.get("word") != null) {
				// match is already converted into begin when the extensions run
				mode.begin("\\b" + mode.get("word") + "\\b");
				mode.scope("keyword");
				mode.remove("word");
			}
		}).contains(new Mode().set("word", "if")), true);
		// className is turned into scope before the compiler extensions of the language
		// run (highlight.js 11.0.0), so a className they set has no effect
		Highlighter.registerLanguage("extensions-classname", hljs -> new Mode().compilerExtensions((mode, parent) -> {
			if (mode.get("word") != null) {
				mode.begin("\\b" + mode.get("word") + "\\b");
				mode.className("keyword");
				mode.remove("word");
			}
		}).contains(new Mode().set("word", "if")), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-keyword\">if</span> iffy",
				hl.highlight("extensions", "if iffy").getValue());
		Assertions.assertEquals("if iffy", hl.highlight("extensions-classname", "if iffy").getValue());
	}

	/** Keywords can be lists, as a whole or per class (highlight.js 10.6.0). */
	@Test
	void keywordLists() {
		Highlighter.registerLanguage("keyword-lists",
				hljs -> new Mode().keywords(Js.objectMap("keyword", Js.list("if", "else"), "literal", "true"))
						.contains(new Mode().begin("\\[").end("]").keywords(Js.list("in"))),
				true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals(
				"<span class=\"hljs-keyword\">if</span> <span class=\"hljs-literal\">true</span> in "
						+ "[<span class=\"hljs-keyword\">in</span>]",
				hl.highlight("keyword-lists", "if true in [in]").getValue());
	}

	/**
	 * Keyword relevance can be a fraction (highlight.js 10.6.0), and so can the
	 * relevance of a mode and of the result, which is not rounded down anymore
	 * (highlight.js 11.0.0).
	 */
	@Test
	void fractionalRelevance() {
		Highlighter.registerLanguage("fractions", hljs -> new Mode().keywords("half|0.5")
				.contains(new Mode().className("string").begin("'").end("'").relevance(1.01)), true);
		var hl = new Highlighter(false);

		Assertions.assertEquals(1.5, hl.highlight("fractions", "half half half").getRelevance());
		Assertions.assertEquals(2, hl.highlight("fractions", "half half half half").getRelevance());
		Assertions.assertEquals(1.01, hl.highlight("fractions", "'x'").getRelevance());
	}

	/**
	 * A mode with beginKeywords has no relevance of its own, only its keywords
	 * count (highlight.js 10.6.0).
	 */
	@Test
	void beginKeywordsHaveNoDoubleRelevance() {
		Highlighter.registerLanguage("begin-keywords",
				hljs -> new Mode().contains(new Mode().beginKeywords("class").end("$")), true);
		var hl = new Highlighter(false);

		Assertions.assertEquals(1, hl.highlight("begin-keywords", "class").getRelevance());
	}

	/**
	 * illegal can be a list of regexes (highlight.js 10.5.0, first used in 10.6.0).
	 */
	@Test
	void illegalList() {
		Highlighter.registerLanguage("illegal-list", hljs -> new Mode().set("illegal", Js.list("%", "\\$")), true);
		var hl = new Highlighter(false);

		Assertions.assertTrue(hl.highlight("illegal-list", "a % b", false).isIllegal());
		Assertions.assertTrue(hl.highlight("illegal-list", "a $ b", false).isIllegal());
		Assertions.assertFalse(hl.highlight("illegal-list", "a b", false).isIllegal());
	}

	/**
	 * MATCH_NOTHING_RE holds a mode open until one of its children ends it
	 * (highlight.js 10.6.0).
	 */
	@Test
	void matchNothingHoldsAModeOpen() {
		Highlighter.registerLanguage("match-nothing", hljs -> new Mode().contains(new Mode().className("string")
				.begin("<").end(hljs.MATCH_NOTHING_RE).contains(new Mode().begin(">").endsParent(true))), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertEquals("<span class=\"hljs-string\">&lt;a b&gt;</span> c",
				hl.highlight("match-nothing", "<a b> c").getValue());
	}

	@Test
	void removeAProperty() {
		var mode = new Mode().begin("a").illegal(null).set("extra", 1);
		mode.remove("begin");
		mode.remove("illegal");
		mode.remove("extra");

		Assertions.assertEquals(List.of(), mode.keys());
	}

	@Test
	void regexHelpers() {
		Assertions.assertEquals("ab", Regex.concat("a", null, "b"));
		Assertions.assertEquals("(?=a)", Regex.lookahead("a"));
		// non-capturing groups since highlight.js 11.0.0
		Assertions.assertEquals("(?:a)*", Regex.anyNumberOfTimes("a"));
		Assertions.assertEquals("(?:a)?", Regex.optional("a"));
		Assertions.assertEquals("(?:a|b)", Regex.either("a", "b"));
		// either(...args, { capture: true })
		Assertions.assertEquals("(a|b)", Regex.either(true, "a", "b"));
	}

	@Test
	void languageCanExtendAnotherLanguage() {
		// arduino is built on cpp, which it imports
		var hl = new Highlighter();

		Assertions.assertEquals(
				"<span class=\"hljs-function\"><span class=\"hljs-type\">int</span> "
						+ "<span class=\"hljs-title\">main</span><span class=\"hljs-params\">()</span> </span>{}",
				hl.highlight("arduino", "int main() {}").getValue());
	}

	@Test
	void sharedListsKeepJavaScriptSemantics() {
		// json.js pushes OBJECT and ARRAY onto TYPES after TYPES was used in
		// VALUE_CONTAINER
		var hl = new Highlighter();

		Assertions.assertEquals("""
				<span class="hljs-punctuation">{</span><span class="hljs-attr">&quot;a&quot;</span>\
				<span class="hljs-punctuation">:</span> <span class="hljs-punctuation">{</span>\
				<span class="hljs-attr">&quot;b&quot;</span><span class="hljs-punctuation">:</span> \
				<span class="hljs-punctuation">[</span><span class="hljs-number">1</span>\
				<span class="hljs-punctuation">]</span><span class="hljs-punctuation">}</span>\
				<span class="hljs-punctuation">}</span>""", hl.highlight("json", "{\"a\": {\"b\": [1]}}").getValue());
	}

	@Test
	void inheritWithAnExplicitNullRemovesAProperty() {
		var hljs = new Hljs(null);
		var mode = hljs.inherit(hljs.QUOTE_STRING_MODE, new Mode().illegal(null));

		Assertions.assertNull(mode.illegal);
		Assertions.assertTrue(mode.has("illegal"));
		Assertions.assertEquals("\"", mode.begin);
		Assertions.assertSame(hljs.QUOTE_STRING_MODE.contains, mode.contains);
		Assertions.assertEquals("\\n", hljs.QUOTE_STRING_MODE.illegal);
	}

	@Test
	void selfIsNotAllowedAtTheTopLevel() {
		Highlighter.registerLanguage("selfish", hljs -> new Mode().contains(Mode.SELF, hljs.QUOTE_STRING_MODE), true);
		var hl = new Highlighter(false);
		hl.disableSafeMode();

		Assertions.assertThrows(IllegalStateException.class, () -> hl.highlight("selfish", "\"a\""));
	}

	@Test
	void selfIsRemovedFromTheTopLevelInSafeMode() {
		Highlighter.registerLanguage("selfish2", hljs -> new Mode().contains(Mode.SELF, hljs.QUOTE_STRING_MODE), true);
		var hl = new Highlighter(false);

		Assertions.assertEquals("<span class=\"hljs-string\">&quot;a&quot;</span>",
				hl.highlight("selfish2", "\"a\"").getValue());
	}

	@Test
	void invalidRegexThrowsWhenTheLanguageIsCompiled() {
		// like in highlight.js, also in safe mode
		Highlighter.registerLanguage("broken", hljs -> new Mode().contains(new Mode().begin("(").end("b")), true);
		var hl = new Highlighter(false);

		Assertions.assertThrows(PatternSyntaxException.class, () -> hl.highlight("broken", "<a>"));
	}

	static Stream<Arguments> jsRegexes() {
		var w = "\\w";
		var s = "[" + JsRegex.SPACE + "]";
		return Stream.of(Arguments.of("empty class", "[]", "(?!)"),
				Arguments.of("negated empty class", "[^]", "[\\s\\S]"),
				Arguments.of("unicode escape", "\\u00C0", "\\u00C0"),
				Arguments.of("unicode code point escape", "\\u{1F600}", "\\x{1F600}"),
				Arguments.of("bracket in class", "[a[]", "[a\\[]"),
				Arguments.of("ampersands in class", "[&&a]", "[\\&\\&a]"),
				Arguments.of("hyphen after class escape", "[\\w-.]", "[" + w + "\\-.]"),
				Arguments.of("hyphen at class end", "[a-]", "[a\\-]"), Arguments.of("identity escape", "\\e", "e"),
				Arguments.of("identity escape of a Java escape", "\\Q\\h", "Qh"),
				Arguments.of("vertical tab", "\\v", "\\x0B"), Arguments.of("NUL", "\\0", "\\x00"),
				Arguments.of("backspace in class", "[\\b]", "[\\x08]"),
				Arguments.of("word boundary", "\\b", JsRegex.WORD_BOUNDARY),
				Arguments.of("not a word boundary", "\\B", JsRegex.NOT_WORD_BOUNDARY),
				Arguments.of("word characters", "\\w+", "\\w+"), Arguments.of("white space", "\\s", s),
				Arguments.of("non white space in class", "[^\\S\\n]", "[^[^" + JsRegex.SPACE + "]\\n]"),
				Arguments.of("literal brace", "@{a}", "@\\{a\\}"), Arguments.of("quantifier", "a{1,2}", "a{1,2}"),
				Arguments.of("dot", ".", "[^" + JsRegex.LINE_TERMINATOR + "]"),
				Arguments.of("backreference", "(a)\\1", "(a)\\1"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("jsRegexes")
	void jsRegexTranslation(String name, String js, String java) {
		Assertions.assertEquals(java, JsRegex.translate(js));
		Pattern.compile(JsRegex.translate(js));
	}

	@Test
	void jsRegexSemantics() {
		// In JS "р1" has a word boundary between the Cyrillic letter and the digit
		Assertions.assertTrue(JsRegex.compile("\\b\\d+", false).matcher("\u04401").find());
		Assertions.assertFalse(JsRegex.compile("\\w", false).matcher("\u0440").find());
		// ... and no word boundaries between Cyrillic letters, not even in Java before
		// JDK 19
		Assertions.assertFalse(JsRegex.compile("\\b", false).matcher("\u0440\u0440").find());
		Assertions.assertTrue(JsRegex.compile("\\B", false).matcher("\u0440\u0440").find());
		Assertions.assertTrue(JsRegex.compile("\\bab\\b", true).matcher("AB").find());
		// \s includes Unicode spaces
		Assertions.assertTrue(JsRegex.compile("^\\s$", false).matcher("\u00a0").find());
		// $ matches before \r, also when it is followed by \n
		Assertions.assertTrue(JsRegex.compile("a$", false).matcher("a\r\nb").find());
		Assertions.assertTrue(JsRegex.compile("^b", false).matcher("a\rb").find());
		// . does not match line terminators
		Assertions.assertFalse(JsRegex.compile("a.b", false).matcher("a\u2028b").find());
		Assertions.assertTrue(JsRegex.compile("a.b", false).matcher("a\u0085b").find());
		Assertions.assertTrue(JsRegex.compile("ABC", true).matcher("abc").find());
		Assertions.assertEquals(3, JsRegex.countMatchGroups("(a)(?:b)(c(d))"));
	}

	@Test
	void unicodePropertyEscapes() {
		// without the u flag \p is the letter p (11.3.0)
		Assertions.assertEquals("p\\{L\\}", JsRegex.translate("\\p{L}"));
		Assertions.assertTrue(JsRegex.compile("^\\p{L}$", false).matcher("p{L}").find());

		Assertions.assertEquals("\\p{IsL}", JsRegex.translate("\\p{L}", true));
		Assertions.assertEquals("\\P{IsAlphabetic}", JsRegex.translate("\\P{Alphabetic}", true));
		Assertions.assertEquals("\\p{sc=Greek}", JsRegex.translate("\\p{Script=Greek}", true));
		Assertions.assertEquals("\\p{gc=Lu}", JsRegex.translate("\\p{gc=Lu}", true));
		Assertions.assertThrows(PatternSyntaxException.class, () -> JsRegex.translate("\\p{scx=Grek}", true));

		// the identifier of Python
		var ident = JsRegex.compile("^[\\p{XID_Start}_]\\p{XID_Continue}*$", false, true);
		for (var name : List.of("fóö", "ÿay", "_x1", "ПРИВЕТ", "名字", "a‍b")) {
			Assertions.assertTrue(ident.matcher(name).find(), name);
		}
		// not in XID_Start or XID_Continue, but in Java's identifier classes
		for (var name : List.of("1a", "a-b", "aⸯ", "ⸯ", "aͺ", "a\u0000", "ำ")) {
			Assertions.assertFalse(ident.matcher(name).find(), name);
		}
		Assertions.assertTrue(JsRegex.compile("^\\P{XID_Start}$", false, true).matcher("1").find());
		Assertions.assertFalse(JsRegex.compile("^[\\P{XID_Continue}]$", false, true).matcher("a").find());
	}

	@Test
	void languageWithUnicodeRegex() {
		Highlighter.registerLanguage("unicode-regex",
				hljs -> new Mode().unicodeRegex(true).contains(new Mode().scope("title").begin("\\p{Lu}+")), true);
		Highlighter.registerLanguage("no-unicode-regex",
				hljs -> new Mode().contains(new Mode().scope("title").begin("\\p{Lu}+")), true);
		var hl = new Highlighter();

		Assertions.assertEquals("a <span class=\"hljs-title\">ÄB</span> p{lu}",
				hl.highlight("unicode-regex", "a ÄB p{lu}").getValue());
		Assertions.assertEquals("a ÄB <span class=\"hljs-title\">p{Lu}</span>",
				hl.highlight("no-unicode-regex", "a ÄB p{Lu}").getValue());
	}

	@Test
	void stringHelpers() {
		Assertions.assertEquals("cde", Js.substr("abcde", 2));
		Assertions.assertEquals("cd", Js.substr("abcde", 2, 2));
		Assertions.assertEquals("de", Js.substr("abcde", -2, 5));
		Assertions.assertEquals("", Js.substr("abcde", 9, 2));
		Assertions.assertEquals("", Js.substr("abcde", 1, -1));
		Assertions.assertEquals("cde", Js.substring("abcde", 2));
		Assertions.assertEquals("abcde", Js.substring("abcde", -2));
		Assertions.assertEquals("", Js.substring("abcde", 9));
		Assertions.assertEquals("bc", Js.substring("abcde", 1, 3));
		Assertions.assertEquals("bc", Js.substring("abcde", 3, 1));
		Assertions.assertEquals("ab", Js.substring("abcde", -1, 2));
		Assertions.assertTrue(Js.ge("5", "0") && Js.le("5", "9") && Js.lt("10", "9") && Js.gt("a", "Z"));
		Assertions.assertFalse(Js.ge(null, "0") || Js.le(null, "9") || Js.lt("a", null) || Js.gt(null, null));
		// UTF-16 code units: a surrogate is less than U+FF5E
		Assertions.assertTrue(Js.lt("\uD83D\uDE00", "\uFF5E"));
		// new RegExp(pattern).source, as given by Node
		Assertions.assertEquals("a\\/b", Js.regExpSource("a/b"));
		Assertions.assertEquals("a\\/b", Js.regExpSource("a\\/b"));
		Assertions.assertEquals("[/]", Js.regExpSource("[/]"));
		Assertions.assertEquals("[a/]\\/", Js.regExpSource("[a/]/"));
		Assertions.assertEquals("[\\]/]\\/", Js.regExpSource("[\\]/]/"));
		Assertions.assertEquals("\\[\\/", Js.regExpSource("\\[/"));
		Assertions.assertEquals("\\\\\\/", Js.regExpSource("\\\\/"));
		Assertions.assertEquals("a\\nb", Js.regExpSource("a\nb"));
		Assertions.assertEquals("a\\nb", Js.regExpSource("a\\\nb"));
		Assertions.assertEquals("x\\u2028", Js.regExpSource("x\u2028"));
		Assertions.assertEquals("(?:)", Js.regExpSource(""));
		var sorted = Js.list("font-weight", "font", "Z", "a", "\uD83D\uDE00", "\uFF5E");
		Assertions.assertSame(sorted, Js.sort(sorted));
		// UTF-16 code units, like JavaScript: the surrogates come before U+FF5E
		Assertions.assertEquals(List.of("Z", "a", "font", "font-weight", "\uD83D\uDE00", "\uFF5E"), sorted);
		Assertions.assertEquals(List.of("\uFF5E", "\uD83D\uDE00", "font-weight", "font", "a", "Z"),
				Js.reverse(Js.sort(sorted)));

		var m = Js.match("x  extends y", "\\s+(extends)\\s+");
		Assertions.assertEquals(1, m.index());
		Assertions.assertEquals("extends", m.group(1));
		Assertions.assertEquals("x  extends y", m.input());
		Assertions.assertNull(Js.match("x", "y"));

		// 11.4.0
		Assertions.assertEquals(List.of("a", "😀", "-"), Js.arrayFrom("a😀-"));
		Assertions.assertEquals("then", Js.toLowerCase("THEN"));
		Assertions.assertEquals("FILE", Js.toUpperCase("file"));
		Assertions.assertEquals("\\[a\\.b\\]\\\\\\/\\-\\{", Regex.escape("[a.b]\\/-{"));
		Assertions.assertTrue(JsRegex.compile(Regex.escape("a+(b)?"), false).matcher("xa+(b)?").find());
		var base = Js.objectMap("keyword", "if", "type", "int");
		var inherited = Js.inheritMap(base, Js.objectMap("type", List.of("bool")));
		Assertions.assertEquals(Js.objectMap("keyword", "if", "type", List.of("bool")), inherited);
		Assertions.assertEquals("int", base.get("type"));
	}

	@Test
	void joinRenumbersBackreferences() {
		Assertions.assertEquals("(a(b)\\2)|(c(d)\\4)", Terminators.joinRe(List.of("a(b)\\1", "c(d)\\1"), "|"));
	}

	private static void walk(Mode mode, Consumer<Mode> callback) {
		LanguageDefinitionTest.walk(mode, callback, Collections.newSetFromMap(new IdentityHashMap<>()));
	}

	private static void walk(Mode mode, Consumer<Mode> callback, Set<Mode> seen) {
		if (!seen.add(mode)) {
			return;
		}
		callback.accept(mode);
		for (List<Mode> children : List.of(LanguageDefinitionTest.nonNull(mode.contains),
				LanguageDefinitionTest.nonNull(mode.cachedVariants))) {
			for (Mode child : children) {
				LanguageDefinitionTest.walk(child, callback, seen);
			}
		}
		if (mode.starts != null) {
			LanguageDefinitionTest.walk(mode.starts, callback, seen);
		}
	}

	private static List<Mode> nonNull(List<Mode> list) {
		return list == null ? List.of() : list;
	}
}
