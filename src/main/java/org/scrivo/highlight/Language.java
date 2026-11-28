/* Copyright (c) 2026 Geert Bergman (geert@scrivo.nl), highlight.java
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 3. Neither the name of "highlight.js", "highlight.java", nor the names of its
 *    contributors may be used to endorse or promote products derived from this
 *    software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 */

package org.scrivo.highlight;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * A registered language: a language definition and its compiled mode tree.
 */
public final class Language {

	private static final List<String> COMMON_KEYWORDS = List.of("of", "and", "for", "in", "not", "or", "if", "then",
			"parent", // common variable name
			"list", // common variable name
			"value"); // common variable name

	private final String id;
	private final LanguageDefinition definition;
	private final Function<String, Language> languageResolver;
	private volatile Mode mode;
	private volatile boolean compiled;

	/**
	 * @param id               the language id, like {@code "javascript"}
	 * @param definition       the language definition
	 * @param languageResolver resolves other languages by name or alias, used by
	 *                         definitions that build upon other languages
	 */
	public Language(String id, LanguageDefinition definition, Function<String, Language> languageResolver) {
		this.id = id;
		this.definition = definition;
		this.languageResolver = languageResolver == null ? name -> null : languageResolver;
	}

	public String getId() {
		return this.id;
	}

	public LanguageDefinition getDefinition() {
		return this.definition;
	}

	/**
	 * Evaluates the language definition anew, like {@code rawDefinition()} in
	 * highlight.js. The result is not compiled and can be modified, which is how a
	 * language can build upon another one.
	 */
	public Mode rawDefinition() {
		return this.definition.define(new Hljs(this.languageResolver));
	}

	/** The mode tree of this language, as defined by its definition. */
	public Mode getMode() {
		var m = this.mode;
		if (m == null) {
			synchronized (this) {
				if (this.mode == null) {
					this.mode = this.rawDefinition();
				}
				m = this.mode;
			}
		}
		return m;
	}

	/** The human readable name of the language, like {@code "JavaScript"}. */
	public String getName() {
		return this.getMode().name;
	}

	public List<String> getAliases() {
		return this.getMode().aliases == null ? List.of() : this.getMode().aliases;
	}

	public boolean isCaseInsensitive() {
		return Mode.is(this.getMode().case_insensitive);
	}

	/** Whether the regular expressions use the JavaScript {@code u} flag. */
	public boolean isUnicodeRegex() {
		return Mode.is(this.getMode().unicodeRegex);
	}

	public boolean isDisableAutodetect() {
		return Mode.is(this.getMode().disableAutodetect);
	}

	/**
	 * The language this language is a superset of, which wins a tie in
	 * auto-detection; null if there is none.
	 */
	public String getSupersetOf() {
		return this.getMode().supersetOf;
	}

	/**
	 * The CSS class name to use for a class name of a mode or keyword: its alias
	 * ({@code classNameAliases}), or the class name itself.
	 */
	String classNameAlias(String className) {
		var aliases = this.getMode().classNameAliases;
		var alias = aliases == null || className == null ? null : aliases.get(className);
		return alias != null && !alias.isEmpty() ? alias : className;
	}

	/**
	 * Compiles the language definition.
	 *
	 * @param safeMode when false, errors in the definition are thrown instead of
	 *                 being worked around
	 */
	void compile(boolean safeMode) {
		if (this.compiled) {
			return;
		}
		synchronized (this) {
			if (this.compiled) {
				return;
			}
			var root = this.getMode();
			// self is not valid at the top-level
			if (root.contains != null && root.contains.contains(Mode.SELF)) {
				if (!safeMode) {
					throw new IllegalStateException("`self` is not supported at the top-level of a language.");
				}
				root.contains = new ArrayList<>(root.contains);
				root.contains.removeIf(c -> c == Mode.SELF);
			}
			new Compiler(this.isCaseInsensitive(), this.isUnicodeRegex(),
					root.compilerExtensions == null ? List.of() : root.compilerExtensions).compileMode(root, null);
			this.compiled = true;
		}
	}

	@Override
	public String toString() {
		return "Language[" + this.id + "]";
	}

	/** Compiles a mode tree (mode_compiler.js in highlight.js). */
	private static final class Compiler {
		private final boolean caseInsensitive;
		private final boolean unicode;
		private final List<Mode.CompilerExtension> extensions;

		Compiler(boolean caseInsensitive, boolean unicode, List<Mode.CompilerExtension> extensions) {
			this.caseInsensitive = caseInsensitive;
			this.unicode = unicode;
			this.extensions = extensions;
		}

		private Pattern langRe(String value) {
			return JsRegex.compile(value, this.caseInsensitive, this.unicode);
		}

		void compileMode(Mode mode, Mode parent) {
			if (mode.compiled) {
				return;
			}

			Compiler.scopeClassName(mode);
			// do this early so compiler extensions generally don't have to worry about
			// the distinction between match/begin
			Compiler.compileMatch(mode);
			Compiler.multiClass(mode);
			Compiler.beforeMatch(mode);

			for (Mode.CompilerExtension extension : this.extensions) {
				extension.apply(mode, parent);
			}

			// __beforeBegin is considered private API, internal use only
			mode.beforeBegin = null;

			Compiler.beginKeywords(mode, parent);
			// do this later so compiler extensions that come earlier have access to the
			// raw array if they wanted to perhaps manipulate it, etc.
			Compiler.compileIllegal(mode);
			// default to 1 relevance if not specified
			if (mode.relevance == null) {
				mode.relevance = 1;
			}

			mode.compiled = true;

			String keywordPattern = null;
			if (mode.keywords instanceof Map<?, ?> map && Compiler.truthy(map.get("$pattern"))) {
				// we need a copy because keywords might be compiled multiple times
				// so we can't go deleting $pattern from the original on the first
				// pass
				Map<Object, Object> copy = new LinkedHashMap<>(map);
				keywordPattern = Js.source(copy.remove("$pattern"));
				mode.keywords = copy;
			}
			if (keywordPattern == null || keywordPattern.isEmpty()) {
				keywordPattern = "\\w+";
			}

			if (Compiler.truthy(mode.keywords)) {
				mode.compiledKeywords = this.compileKeywords(mode.keywords);
			}

			mode.keywordPatternRe = this.langRe(keywordPattern);

			if (parent != null) {
				if (!Compiler.truthy(mode.begin)) {
					mode.begin = "\\B|\\b";
				}
				mode.beginRe = this.langRe(Compiler.regex(mode.begin));
				if (!Compiler.truthy(mode.end) && !Mode.is(mode.endsWithParent)) {
					mode.end = "\\B|\\b";
				}
				if (Compiler.truthy(mode.end)) {
					mode.endRe = this.langRe(Compiler.regex(mode.end));
				}
				mode.terminatorEnd = mode.end == null ? "" : Compiler.regex(mode.end);
				if (Mode.is(mode.endsWithParent) && parent.terminatorEnd != null && !parent.terminatorEnd.isEmpty()) {
					mode.terminatorEnd += (Compiler.truthy(mode.end) ? "|" : "") + parent.terminatorEnd;
				}
			}
			if (mode.illegal != null && !"".equals(mode.illegal)) {
				mode.illegalRe = this.langRe((String) mode.illegal);
			}
			List<Mode> expanded = new ArrayList<>();
			if (mode.contains != null) {
				for (Mode c : mode.contains) {
					expanded.addAll(Compiler.expandOrCloneMode(c == Mode.SELF ? mode : c));
				}
			}
			mode.contains = expanded;
			for (Mode c : mode.contains) {
				this.compileMode(c, mode);
			}

			if (mode.starts != null) {
				this.compileMode(mode.starts, parent);
			}

			mode.terminators = new Terminators(mode, this.caseInsensitive, this.unicode);
		}

		/**
		 * Whether a value is truthy in JavaScript: not null, false or an empty string.
		 */
		private static boolean truthy(Object value) {
			return value != null && !Boolean.FALSE.equals(value) && !"".equals(value);
		}

		/** A regex of a compiled mode, which is a single regex by now. */
		private static String regex(Object value) {
			if (value instanceof List) {
				throw new IllegalStateException("A list of regexes needs a scope for them (beginScope or endScope)");
			}
			return Js.source(value);
		}

		/** `className` is the old name of `scope` (compiler_extensions.js). */
		private static void scopeClassName(Mode mode) {
			if (mode.has("className")) {
				mode.set("scope", mode.className);
				mode.remove("className");
			}
		}

		/**
		 * `match` to match a single expression for readability
		 * (compiler_extensions.js).
		 */
		private static void compileMatch(Mode mode) {
			if (!Compiler.truthy(mode.match)) {
				return;
			}
			if (Compiler.truthy(mode.begin) || Compiler.truthy(mode.end)) {
				throw new IllegalStateException("begin & end are not supported with match");
			}
			mode.begin = mode.match;
			mode.remove("match");
		}

		/**
		 * Scopes for the parts of a begin or end of several regexes, and for the whole
		 * match of the begin and end (ext/multi_class.js).
		 */
		private static void multiClass(Mode mode) {
			// this exists only to allow `scope: {}` to be used beside `match:`,
			// otherwise `beginScope` would be necessary and that would look weird
			if (mode.scope instanceof Map) {
				mode.beginScope = mode.scope;
				mode.remove("scope");
			}

			if (mode.beginScope instanceof String s) {
				mode.beginScope = new Mode.Scopes(s, null, null);
			}
			if (mode.endScope instanceof String s) {
				mode.endScope = new Mode.Scopes(s, null, null);
			}

			if (mode.begin instanceof List<?> regexes) {
				if (Mode.is(mode.skip) || Mode.is(mode.excludeBegin) || Mode.is(mode.returnBegin)) {
					throw new IllegalStateException(
							"skip, excludeBegin, returnBegin not compatible with beginScope: {}");
				}
				if (mode.beginScope == null) {
					throw new IllegalStateException("beginScope must be object");
				}
				mode.beginScope = Compiler.remapScopeNames(mode.beginScope, regexes);
				mode.begin = Compiler.joinRegexes(regexes);
			}
			if (mode.end instanceof List<?> regexes) {
				if (Mode.is(mode.skip) || Mode.is(mode.excludeEnd) || Mode.is(mode.returnEnd)) {
					throw new IllegalStateException("skip, excludeEnd, returnEnd not compatible with endScope: {}");
				}
				if (mode.endScope == null) {
					throw new IllegalStateException("endScope must be object");
				}
				mode.endScope = Compiler.remapScopeNames(mode.endScope, regexes);
				mode.end = Compiler.joinRegexes(regexes);
			}
		}

		/**
		 * Renumbers the scopes of the regexes to the groups of the joined regex: like
		 * {@code (a)(((b)))(c)}, where the regexes are the groups 1, 2 and 5. Only
		 * these groups are output.
		 */
		private static Mode.Scopes remapScopeNames(Object scopes, List<?> regexes) {
			Map<Integer, String> positions = new HashMap<>();
			Set<Integer> emit = new HashSet<>();
			var offset = 0;
			for (var i = 1; i <= regexes.size(); i++) {
				positions.put(i + offset, scopes instanceof Map<?, ?> map ? Compiler.scopeOf(map, i) : null);
				emit.add(i + offset);
				offset += JsRegex.countMatchGroups(Js.source(regexes.get(i - 1)));
			}
			return new Mode.Scopes(null, positions, emit);
		}

		/** The scope of a regex by its number, the key can be a number or a string. */
		private static String scopeOf(Map<?, ?> scopes, int i) {
			for (Map.Entry<?, ?> e : scopes.entrySet()) {
				if (String.valueOf(e.getKey()).equals(String.valueOf(i))) {
					return e.getValue() == null ? null : String.valueOf(e.getValue());
				}
			}
			return null;
		}

		/**
		 * The regexes joined, each in a group, with their backreferences renumbered.
		 */
		private static String joinRegexes(List<?> regexes) {
			List<String> sources = new ArrayList<>();
			for (Object regex : regexes) {
				sources.add(Js.source(regex));
			}
			return Terminators.joinRe(sources, "");
		}

		/**
		 * `beforeMatch` acts as a "qualifier" for the match: the full match begin must
		 * be [beforeMatch][begin] (exts/before_match.js).
		 */
		private static void beforeMatch(Mode mode) {
			if (mode.beforeMatch == null || mode.beforeMatch.isEmpty()) {
				return;
			}
			// starts conflicts with endsParent which we need to make sure the child
			// rule is not matched multiple times
			if (mode.starts != null) {
				throw new IllegalStateException("beforeMatch cannot be used with starts");
			}

			var originalMode = new Mode();
			originalMode.assign(mode);
			for (String key : mode.keys()) {
				mode.remove(key);
			}

			mode.keywords = originalMode.keywords;
			mode.begin = Regex.concat(originalMode.beforeMatch, Regex.lookahead(Compiler.regex(originalMode.begin)));
			mode.starts = new Mode().relevance(0).contains(originalMode.endsParent(true));
			mode.relevance = 0;

			originalMode.remove("beforeMatch");
		}

		/**
		 * Allow `illegal` to contain a list of illegal values (compiler_extensions.js).
		 */
		private static void compileIllegal(Mode mode) {
			if (!(mode.illegal instanceof List<?> list)) {
				return;
			}
			var alternatives = new String[list.size()];
			for (var i = 0; i < alternatives.length; i++) {
				alternatives[i] = Js.source(list.get(i));
			}
			mode.illegal = Regex.either(alternatives);
		}

		/** `beginKeywords` syntactic sugar (compiler_extensions.js). */
		private static void beginKeywords(Mode mode, Mode parent) {
			if (parent == null || mode.beginKeywords == null || mode.beginKeywords.isEmpty()) {
				return;
			}
			// for languages with keywords that include non-word characters checking for
			// a word boundary is not sufficient, so instead we check for a word boundary
			// or whitespace - this does no harm in any case since our keyword engine
			// doesn't allow spaces in keywords anyways and we still check for the boundary
			// first
			mode.begin = "\\b(" + String.join("|", mode.beginKeywords.split(" ", -1)) + ")(?!\\.)(?=\\b|\\s)";
			mode.beforeBegin = Compiler::skipIfHasPrecedingDot;
			if (mode.keywords == null || "".equals(mode.keywords)) {
				mode.keywords = mode.beginKeywords;
			}
			mode.remove("beginKeywords");

			// prevents double relevance, the keywords themselves provide
			// relevance, the mode doesn't need to double it
			if (mode.relevance == null) {
				mode.relevance = 0;
			}
		}

		/**
		 * Skip a match if it has a preceding dot
		 *
		 * This is used for `beginKeywords` to prevent matching expressions such as
		 * `bob.keyword.do()`. The mode compiler automatically wires this up as a
		 * special _internal_ 'on:begin' callback for modes with `beginKeywords`
		 */
		private static void skipIfHasPrecedingDot(Match match, Response response) {
			var before = match.index() - 1;
			if (before >= 0 && match.input().charAt(before) == '.') {
				response.ignoreMatch();
			}
		}

		private static boolean dependencyOnParent(Mode mode) {
			while (mode != null) {
				if (Mode.is(mode.endsWithParent)) {
					return true;
				}
				mode = mode.starts;
			}
			return false;
		}

		private static List<Mode> expandOrCloneMode(Mode mode) {
			if (mode.variants != null && !mode.variants.isEmpty() && mode.cachedVariants == null) {
				// build the list before assigning it, so the variants don't inherit a partial
				// list
				List<Mode> cachedVariants = new ArrayList<>();
				for (Mode variant : mode.variants) {
					cachedVariants.add(Hljs.merge(mode, new Mode().variants((List<Mode>) null), variant));
				}
				mode.cachedVariants = cachedVariants;
			}

			// EXPAND
			// if we have variants then essentially "replace" the mode with the variants
			// this happens in compileMode, where this function is called from
			if (mode.cachedVariants != null) {
				return mode.cachedVariants;
			}

			// CLONE
			// if we have dependencies on parents then we need a unique
			// instance of ourselves, so we can be reused with many
			// different parents without issue
			if (Compiler.dependencyOnParent(mode)) {
				return List
						.of(Hljs.merge(mode, new Mode().starts(mode.starts != null ? Hljs.merge(mode.starts) : null)));
			}

			// no special dependency issues, just return ourselves
			return List.of(mode);
		}

		/**
		 * Compiles the keywords: a string of keywords, a list of keywords, or a map of
		 * class names to such strings or lists (compile_keywords.js).
		 */
		private Map<String, Mode.Keyword> compileKeywords(Object rawKeywords) {
			Map<String, Mode.Keyword> compiled = new HashMap<>();
			this.compileKeywords(rawKeywords, "keyword", compiled);
			return compiled;
		}

		private void compileKeywords(Object rawKeywords, String className, Map<String, Mode.Keyword> compiled) {
			if (rawKeywords instanceof String s) {
				this.compileList(className, List.of(s.split(" ", -1)), compiled);
			} else if (rawKeywords instanceof List<?> list) {
				List<String> keywords = new ArrayList<>();
				for (Object keyword : list) {
					keywords.add(String.valueOf(keyword));
				}
				this.compileList(className, keywords, compiled);
			} else if (rawKeywords instanceof Map<?, ?> map) {
				// collapse all our objects back into the parent object
				for (Map.Entry<?, ?> e : map.entrySet()) {
					this.compileKeywords(e.getValue(), (String) e.getKey(), compiled);
				}
			}
		}

		private void compileList(String className, List<String> keywordList, Map<String, Mode.Keyword> compiled) {
			for (String keyword : keywordList) {
				if (this.caseInsensitive) {
					keyword = keyword.toLowerCase(Locale.ROOT);
				}
				var pair = keyword.split("\\|", -1);
				var providedScore = pair.length > 1 ? pair[1] : null;
				compiled.put(pair[0], new Mode.Keyword(className, Compiler.scoreForKeyword(pair[0], providedScore)));
			}
		}

		private static double scoreForKeyword(String keyword, String providedScore) {
			// manual scores always win over common keywords, also a score of "0" (which is
			// truthy in JS)
			if (providedScore != null && !providedScore.isEmpty()) {
				try {
					// like Number(): scores can be fractions, like "1.5"
					return Double.parseDouble(providedScore.trim());
				} catch (NumberFormatException e) {
					return 0;
				}
			}
			return Language.COMMON_KEYWORDS.contains(keyword.toLowerCase(Locale.ROOT)) ? 0 : 1;
		}
	}

}
