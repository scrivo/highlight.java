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
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A mode of a language definition, the Java counterpart of a mode object in a
 * highlight.js language definition.
 * <p>
 * The public fields carry the same names and meaning as their highlight.js
 * counterparts and can be read and written directly, which is what the
 * generated language definitions do when they build upon other modes. The
 * fluent setters of the same names make it convenient to define modes:
 *
 * <pre>
 * new Mode().scope("string").begin("'").end("'").contains(hljs.BACKSLASH_ESCAPE);
 * </pre>
 *
 * Regular expressions ({@link #begin}, {@link #end}, {@link #match},
 * {@link #illegal} and {@link #beforeMatch}) use JavaScript syntax, they are
 * translated when the language is compiled.
 * <p>
 * Like in JavaScript, a property can be present with a {@code null} value (e.g.
 * {@code hljs.inherit(hljs.QUOTE_STRING_MODE, new Mode().illegal(null))}
 * removes the illegal pattern of the inherited mode). Setting a property to
 * null through its setter records this, so {@link Hljs#inherit} can honor it.
 *
 * @see <a href=
 *      "https://highlightjs.readthedocs.io/en/latest/reference.html">Mode
 *      reference</a>
 */
public class Mode {

	/**
	 * Stands for {@code 'self'} in a list of contained modes: the mode containing
	 * the list.
	 */
	public static final Mode SELF = new Mode();

	// ---- language properties (only used on the top level mode)

	/** The human readable name of the language. */
	public String name;

	/** Other names of the language. */
	public List<String> aliases;

	/** Whether the keywords and regular expressions are case insensitive. */
	public Boolean case_insensitive;

	/**
	 * Whether the regular expressions of the language use the JavaScript {@code u}
	 * flag, for Unicode property escapes like {@code \p{L}}.
	 */
	public Boolean unicodeRegex;

	/** Whether the language is excluded from auto-detection. */
	public Boolean disableAutodetect;

	/**
	 * The language this language is a superset of, like {@code "cpp"} for Arduino:
	 * the base language wins a tie in auto-detection.
	 */
	public String supersetOf;

	/**
	 * CSS class names to use instead of the class names of the modes and keywords,
	 * like {@code "built_in"} for {@code "builtin-symbol"}.
	 */
	public Map<String, String> classNameAliases;

	// ---- mode properties

	/**
	 * The old name of {@link #scope}, which it is turned into when the language is
	 * compiled.
	 */
	public Object className;

	/**
	 * The scope (CSS class) of the mode: a name like {@code "string"} or
	 * {@code "title.class"} (several classes, {@code hljs-title class_}), or, for a
	 * {@link #begin} or {@link #match} of several regexes, a {@code Map} of the
	 * numbers of the regexes (from 1) to the scopes of what they match (a shorthand
	 * for {@link #beginScope}).
	 */
	public Object scope;

	/**
	 * The scope of the text matched by {@link #begin}: a name, or a {@code Map} of
	 * the numbers of the regexes of a begin of several regexes to scopes.
	 */
	public Object beginScope;

	/**
	 * The scope of the text matched by {@link #end}: a name, or a {@code Map} of
	 * the numbers of the regexes of an end of several regexes to scopes.
	 */
	public Object endScope;

	/**
	 * A regex that matches the mode as a whole, a shorthand for a mode with only a
	 * {@link #begin}; a {@code String}, or a {@code List<String>} of regexes that
	 * match one after the other.
	 */
	public Object match;

	/**
	 * The regex where the mode begins: a {@code String}, or a {@code List<String>}
	 * of regexes that match one after the other (each can have its own scope, see
	 * {@link #beginScope}).
	 */
	public Object begin;

	/**
	 * The regex where the mode ends: a {@code String}, or a {@code List<String>} of
	 * regexes that match one after the other (each can have its own scope, see
	 * {@link #endScope}).
	 */
	public Object end;

	/**
	 * A regex that must match before {@link #begin} for the mode to begin, without
	 * being part of the mode.
	 */
	public String beforeMatch;
	public String beginKeywords;
	public Boolean endsWithParent;
	public Boolean endsParent;

	/**
	 * The keywords: a string of keywords, a {@code List<String>} of keywords, or a
	 * {@code Map} of keyword class names to such strings or lists.
	 */
	public Object keywords;

	/**
	 * The illegal pattern: a regex, or a {@code List<String>} of regexes of which
	 * any is illegal (set with {@code set("illegal", list)}).
	 */
	public Object illegal;
	public Boolean excludeBegin;
	public Boolean excludeEnd;
	public Boolean returnBegin;
	public Boolean returnEnd;
	public List<Mode> contains;
	public Mode starts;
	public List<Mode> variants;
	/** The relevance, which can be a fraction (like {@code 1.01}). */
	public Number relevance;

	/**
	 * The sub-language: a language name, or a {@code List<String>} of languages to
	 * detect from.
	 */
	public Object subLanguage;

	public Boolean skip;

	/**
	 * Called when the mode begins ({@code on:begin} in highlight.js); the callback
	 * can ignore the match with {@link Response#ignoreMatch()}.
	 */
	public Callback onBegin;

	/**
	 * Called when the mode ends ({@code on:end} in highlight.js); the callback can
	 * ignore the match with {@link Response#ignoreMatch()}.
	 */
	public Callback onEnd;

	/**
	 * Functions that change the modes of the language when it is compiled, before
	 * the built-in ones ({@code compilerExtensions} in highlight.js); only used on
	 * the top level mode.
	 */
	public List<CompilerExtension> compilerExtensions;

	/**
	 * Properties that are not known to the highlighter, kept for language
	 * definitions to share data.
	 */
	public Map<String, Object> extra;

	/** The names of the properties that were explicitly set to null. */
	private Set<String> nulls;

	// ---- compiled state, set when the language is compiled

	boolean compiled;
	Map<String, Keyword> compiledKeywords;
	Pattern keywordPatternRe;
	/**
	 * The internal callback called before {@link #onBegin} ({@code __beforeBegin}
	 * in highlight.js).
	 */
	Callback beforeBegin;

	Pattern beginRe;
	Pattern endRe;
	Pattern illegalRe;
	String terminatorEnd;
	Terminators terminators;
	List<Mode> cachedVariants;

	/** A compiled keyword: its scope and relevance. */
	record Keyword(String className, double relevance) {
	}

	/**
	 * A compiled {@link #beginScope} or {@link #endScope}, which replaces it when
	 * the language is compiled, like in highlight.js: a scope for the whole match
	 * ({@code _wrap}), or the scopes of the groups of the joined regexes
	 * ({@code _multi}), with the groups that are the regexes themselves
	 * ({@code _emit}).
	 */
	record Scopes(String wrap, Map<Integer, String> names, Set<Integer> emit) {
		boolean multi() {
			return this.names != null;
		}
	}

	/** The scope when it is a name, null otherwise. */
	String scopeName() {
		return this.scope instanceof String s && !s.isEmpty() ? s : null;
	}

	/** A compiler extension, see {@link #compilerExtensions}. */
	@FunctionalInterface
	public interface CompilerExtension {
		/**
		 * @param mode   the mode that is compiled, which may be changed
		 * @param parent the mode that contains it, null for the top level mode
		 */
		void apply(Mode mode, Mode parent);
	}

	/** A callback of a mode, see {@link #onBegin} and {@link #onEnd}. */
	@FunctionalInterface
	public interface Callback {
		/**
		 * @param match    the match of the begin or end pattern
		 * @param response to ignore the match, or to keep data between callbacks
		 */
		void call(Match match, Response response);
	}

	// ---- fluent setters

	public Mode name(String value) {
		this.name = this.record("name", value);
		return this;
	}

	public Mode aliases(String... values) {
		return this.aliases(new ArrayList<>(Arrays.asList(values)));
	}

	public Mode aliases(List<String> values) {
		this.aliases = this.record("aliases", values);
		return this;
	}

	public Mode case_insensitive(Boolean value) {
		this.case_insensitive = this.record("case_insensitive", value);
		return this;
	}

	public Mode unicodeRegex(Boolean value) {
		this.unicodeRegex = this.record("unicodeRegex", value);
		return this;
	}

	public Mode disableAutodetect(Boolean value) {
		this.disableAutodetect = this.record("disableAutodetect", value);
		return this;
	}

	public Mode supersetOf(String value) {
		this.supersetOf = this.record("supersetOf", value);
		return this;
	}

	public Mode classNameAliases(Map<String, String> value) {
		this.classNameAliases = this.record("classNameAliases", value);
		return this;
	}

	/** Sets the scope by its old name, see {@link #scope(String)}. */
	public Mode className(String value) {
		this.className = this.record("className", value);
		return this;
	}

	/** Sets the scopes by their old name, see {@link #scope(Map)}. */
	public Mode className(Map<Integer, String> value) {
		this.className = this.record("className", value);
		return this;
	}

	/** @param value a scope like {@code "string"} or {@code "title.function"} */
	public Mode scope(String value) {
		this.scope = this.record("scope", value);
		return this;
	}

	/**
	 * @param value the numbers of the regexes of a {@link #begin} or {@link #match}
	 *              of several regexes (from 1) mapped to their scopes
	 */
	public Mode scope(Map<Integer, String> value) {
		this.scope = this.record("scope", value);
		return this;
	}

	public Mode beginScope(String value) {
		this.beginScope = this.record("beginScope", value);
		return this;
	}

	public Mode beginScope(Map<Integer, String> value) {
		this.beginScope = this.record("beginScope", value);
		return this;
	}

	public Mode endScope(String value) {
		this.endScope = this.record("endScope", value);
		return this;
	}

	public Mode endScope(Map<Integer, String> value) {
		this.endScope = this.record("endScope", value);
		return this;
	}

	public Mode match(String value) {
		this.match = this.record("match", value);
		return this;
	}

	/** @param values regexes that match one after the other */
	public Mode match(List<String> values) {
		this.match = this.record("match", values);
		return this;
	}

	public Mode beforeMatch(String value) {
		this.beforeMatch = this.record("beforeMatch", value);
		return this;
	}

	public Mode compilerExtensions(CompilerExtension... values) {
		return this.compilerExtensions(new ArrayList<>(Arrays.asList(values)));
	}

	public Mode compilerExtensions(List<CompilerExtension> values) {
		this.compilerExtensions = this.record("compilerExtensions", values);
		return this;
	}

	public Mode begin(String value) {
		this.begin = this.record("begin", value);
		return this;
	}

	/** @param values regexes that match one after the other */
	public Mode begin(List<String> values) {
		this.begin = this.record("begin", values);
		return this;
	}

	public Mode end(String value) {
		this.end = this.record("end", value);
		return this;
	}

	/** @param values regexes that match one after the other */
	public Mode end(List<String> values) {
		this.end = this.record("end", values);
		return this;
	}

	public Mode beginKeywords(String value) {
		this.beginKeywords = this.record("beginKeywords", value);
		return this;
	}

	public Mode endsWithParent(Boolean value) {
		this.endsWithParent = this.record("endsWithParent", value);
		return this;
	}

	public Mode endsParent(Boolean value) {
		this.endsParent = this.record("endsParent", value);
		return this;
	}

	/**
	 * @param value space separated keywords, optionally followed by {@code |} and a
	 *              relevance, as in {@code "if else|0"}
	 */
	public Mode keywords(String value) {
		this.keywords = this.record("keywords", value);
		return this;
	}

	/**
	 * @param value keyword class names (like {@code "keyword"} or
	 *              {@code "built_in"}) mapped to space separated keywords or to
	 *              lists of keywords
	 */
	public Mode keywords(Map<String, ?> value) {
		this.keywords = this.record("keywords", value);
		return this;
	}

	/**
	 * @param values keywords, each optionally followed by {@code |} and a relevance
	 */
	public Mode keywords(List<String> values) {
		this.keywords = this.record("keywords", values);
		return this;
	}

	public Mode illegal(String value) {
		this.illegal = this.record("illegal", value);
		return this;
	}

	public Mode excludeBegin(Boolean value) {
		this.excludeBegin = this.record("excludeBegin", value);
		return this;
	}

	public Mode excludeEnd(Boolean value) {
		this.excludeEnd = this.record("excludeEnd", value);
		return this;
	}

	public Mode returnBegin(Boolean value) {
		this.returnBegin = this.record("returnBegin", value);
		return this;
	}

	public Mode returnEnd(Boolean value) {
		this.returnEnd = this.record("returnEnd", value);
		return this;
	}

	/**
	 * Sets the contained modes to a new list holding the given modes, use
	 * {@link #SELF} for {@code 'self'}.
	 */
	public Mode contains(Mode... values) {
		return this.contains(new ArrayList<>(Arrays.asList(values)));
	}

	/** Sets the contained modes to the given list, which is not copied. */
	public Mode contains(List<Mode> values) {
		this.contains = this.record("contains", values);
		return this;
	}

	public Mode starts(Mode value) {
		this.starts = this.record("starts", value);
		return this;
	}

	public Mode variants(Mode... values) {
		return this.variants(new ArrayList<>(Arrays.asList(values)));
	}

	public Mode variants(List<Mode> values) {
		this.variants = this.record("variants", values);
		return this;
	}

	/** @param value the relevance, can be a fraction (like {@code 1.01}) */
	public Mode relevance(Number value) {
		this.relevance = this.record("relevance", value);
		return this;
	}

	public Mode subLanguage(String value) {
		this.subLanguage = this.record("subLanguage", value);
		return this;
	}

	public Mode subLanguage(List<String> value) {
		this.subLanguage = this.record("subLanguage", value);
		return this;
	}

	public Mode skip(Boolean value) {
		this.skip = this.record("skip", value);
		return this;
	}

	/** Sets the {@code on:begin} callback. */
	public Mode onBegin(Callback value) {
		this.onBegin = this.record("on:begin", value);
		return this;
	}

	/** Sets the {@code on:end} callback. */
	public Mode onEnd(Callback value) {
		this.onEnd = this.record("on:end", value);
		return this;
	}

	/**
	 * Sets a property by name, as a property assignment would in JavaScript.
	 * Properties not known to the highlighter are stored in {@link #extra}.
	 *
	 * @throws ClassCastException if the value has the wrong type for a known
	 *                            property
	 */
	@SuppressWarnings("unchecked")
	public Mode set(String key, Object value) {
		switch (key) {
		case "name" -> this.name((String) value);
		case "aliases" -> this.aliases((List<String>) value);
		case "case_insensitive" -> this.case_insensitive((Boolean) value);
		case "unicodeRegex" -> this.unicodeRegex((Boolean) value);
		case "disableAutodetect" -> this.disableAutodetect((Boolean) value);
		case "supersetOf" -> this.supersetOf((String) value);
		case "classNameAliases" -> this.classNameAliases((Map<String, String>) value);
		case "className" -> this.className = this.record(key, Mode.checkScope(key, value));
		case "scope" -> this.scope = this.record(key, Mode.checkScope(key, value));
		case "beginScope" -> this.beginScope = this.record(key, Mode.checkScope(key, value));
		case "endScope" -> this.endScope = this.record(key, Mode.checkScope(key, value));
		case "match" -> this.match = this.record(key, Mode.checkRegex(key, value));
		case "beforeMatch" -> this.beforeMatch((String) value);
		case "compilerExtensions" -> this.compilerExtensions((List<CompilerExtension>) value);
		case "begin" -> this.begin = this.record(key, Mode.checkRegex(key, value));
		case "end" -> this.end = this.record(key, Mode.checkRegex(key, value));
		case "beginKeywords" -> this.beginKeywords((String) value);
		case "endsWithParent" -> this.endsWithParent((Boolean) value);
		case "endsParent" -> this.endsParent((Boolean) value);
		case "keywords" -> this.keywords = this.record(key, Mode.checkKeywords(value));
		case "illegal" -> this.illegal = this.record(key, Mode.checkIllegal(value));
		case "excludeBegin" -> this.excludeBegin((Boolean) value);
		case "excludeEnd" -> this.excludeEnd((Boolean) value);
		case "returnBegin" -> this.returnBegin((Boolean) value);
		case "returnEnd" -> this.returnEnd((Boolean) value);
		case "contains" -> this.contains((List<Mode>) value);
		case "starts" -> this.starts((Mode) value);
		case "variants" -> this.variants((List<Mode>) value);
		case "relevance" -> this.relevance((Number) value);
		case "subLanguage" -> this.subLanguage = this.record(key, Mode.checkSubLanguage(value));
		case "skip" -> this.skip((Boolean) value);
		case "on:begin" -> this.onBegin((Callback) value);
		case "on:end" -> this.onEnd((Callback) value);
		default -> {
			if (this.extra == null) {
				this.extra = new LinkedHashMap<>();
			}
			this.extra.put(key, value);
		}
		}
		return this;
	}

	/**
	 * Reads a property by name, as a property access would in JavaScript.
	 *
	 * @return the value, or null when the property is not set
	 */
	public Object get(String key) {
		return switch (key) {
		case "name" -> this.name;
		case "aliases" -> this.aliases;
		case "case_insensitive" -> this.case_insensitive;
		case "unicodeRegex" -> this.unicodeRegex;
		case "disableAutodetect" -> this.disableAutodetect;
		case "supersetOf" -> this.supersetOf;
		case "classNameAliases" -> this.classNameAliases;
		case "className" -> this.className;
		case "scope" -> this.scope;
		case "beginScope" -> this.beginScope;
		case "endScope" -> this.endScope;
		case "match" -> this.match;
		case "beforeMatch" -> this.beforeMatch;
		case "compilerExtensions" -> this.compilerExtensions;
		case "begin" -> this.begin;
		case "end" -> this.end;
		case "beginKeywords" -> this.beginKeywords;
		case "endsWithParent" -> this.endsWithParent;
		case "endsParent" -> this.endsParent;
		case "keywords" -> this.keywords;
		case "illegal" -> this.illegal;
		case "excludeBegin" -> this.excludeBegin;
		case "excludeEnd" -> this.excludeEnd;
		case "returnBegin" -> this.returnBegin;
		case "returnEnd" -> this.returnEnd;
		case "contains" -> this.contains;
		case "starts" -> this.starts;
		case "variants" -> this.variants;
		case "relevance" -> this.relevance;
		case "subLanguage" -> this.subLanguage;
		case "skip" -> this.skip;
		case "on:begin" -> this.onBegin;
		case "on:end" -> this.onEnd;
		default -> this.extra == null ? null : this.extra.get(key);
		};
	}

	/**
	 * The names of the properties of this mode, in a fixed order: the ones that
	 * have a value and the ones that were explicitly set to null.
	 */
	public List<String> keys() {
		List<String> keys = new ArrayList<>();
		for (String key : Mode.PROPERTIES) {
			if (this.get(key) != null || this.nulls != null && this.nulls.contains(key)) {
				keys.add(key);
			}
		}
		if (this.extra != null) {
			keys.addAll(this.extra.keySet());
		}
		return keys;
	}

	/**
	 * Whether a property is present, either with a value or explicitly set to null.
	 */
	public boolean has(String key) {
		return this.get(key) != null || this.nulls != null && this.nulls.contains(key)
				|| this.extra != null && this.extra.containsKey(key);
	}

	private static final List<String> PROPERTIES = List.of("name", "aliases", "case_insensitive", "unicodeRegex",
			"disableAutodetect", "supersetOf", "classNameAliases", "compilerExtensions", "className", "scope",
			"beginScope", "endScope", "match", "beforeMatch", "begin", "end", "beginKeywords", "endsWithParent",
			"endsParent", "keywords", "illegal", "excludeBegin", "excludeEnd", "returnBegin", "returnEnd", "contains",
			"starts", "variants", "relevance", "subLanguage", "skip", "on:begin", "on:end");

	/**
	 * Removes a property, like {@code delete mode[key]} in JavaScript: unlike
	 * setting it to null, the property is no longer present.
	 */
	public void remove(String key) {
		if (Mode.PROPERTIES.contains(key)) {
			this.set(key, null);
			this.nulls.remove(key);
		} else if (this.extra != null) {
			this.extra.remove(key);
		}
	}

	/**
	 * Copies the properties of another mode into this one (a shallow copy, like
	 * JavaScript's object spread).
	 */
	void assign(Mode other) {
		for (String key : other.keys()) {
			this.set(key, other.get(key));
		}
	}

	private <T> T record(String key, T value) {
		if (value == null) {
			if (this.nulls == null) {
				this.nulls = new HashSet<>();
			}
			this.nulls.add(key);
		} else if (this.nulls != null) {
			this.nulls.remove(key);
		}
		return value;
	}

	private static Object checkScope(String key, Object value) {
		if (value == null || value instanceof String || value instanceof Map || value instanceof Scopes) {
			return value;
		}
		throw new ClassCastException(key + " must be a String or a Map, got " + value.getClass().getName());
	}

	private static Object checkRegex(String key, Object value) {
		if (value == null || value instanceof String || value instanceof List) {
			return value;
		}
		throw new ClassCastException(key + " must be a String or a List, got " + value.getClass().getName());
	}

	private static Object checkKeywords(Object value) {
		if (value == null || value instanceof String || value instanceof Map || value instanceof List) {
			return value;
		}
		throw new ClassCastException("keywords must be a String, a List or a Map, got " + value.getClass().getName());
	}

	private static Object checkIllegal(Object value) {
		if (value == null || value instanceof String || value instanceof List) {
			return value;
		}
		throw new ClassCastException("illegal must be a String or a List, got " + value.getClass().getName());
	}

	private static Object checkSubLanguage(Object value) {
		if (value == null || value instanceof String || value instanceof List) {
			return value;
		}
		throw new ClassCastException("subLanguage must be a String or a List, got " + value.getClass().getName());
	}

	static boolean is(Boolean value) {
		return value != null && value;
	}

}
