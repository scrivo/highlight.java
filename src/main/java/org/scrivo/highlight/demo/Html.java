package org.scrivo.highlight.demo;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.scrivo.highlight.languages.Registry;

/** HTML helpers for the pages of the demos. */
final class Html {

	/**
	 * highlight.js and its stylesheets on cdnjs, the version that highlight.java is
	 * based on: {@code highlight.min.js} (the common languages),
	 * {@code languages/<language>.min.js} and {@code styles/<name>.min.css}.
	 */
	static final String HLJS_CDN = "https://cdnjs.cloudflare.com/ajax/libs/highlight.js/"
			+ Registry.HIGHLIGHT_JS_VERSION;

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)\\}");

	private Html() {
	}

	/**
	 * Escapes text for use in HTML, in element content as well as in quoted
	 * attribute values.
	 */
	static String escape(String s) {
		var sb = new StringBuilder(s.length());
		for (char c : s.toCharArray()) {
			switch (c) {
			case '&' -> sb.append("&amp;");
			case '<' -> sb.append("&lt;");
			case '>' -> sb.append("&gt;");
			case '"' -> sb.append("&quot;");
			case '\'' -> sb.append("&#39;");
			default -> sb.append(c);
			}
		}
		return sb.toString();
	}

	/**
	 * Fills in the {@code {name}} placeholders of a template in a single pass, so a
	 * value that contains a placeholder (like a file called {@code {code}.txt}) is
	 * not filled in again. Unknown placeholders, and braces in CSS and JavaScript,
	 * stay as they are.
	 */
	static String fill(String template, Map<String, String> values) {
		var m = Html.PLACEHOLDER.matcher(template);
		var sb = new StringBuilder();
		while (m.find()) {
			var value = values.get(m.group(1));
			m.appendReplacement(sb, Matcher.quoteReplacement(value != null ? value : m.group()));
		}
		m.appendTail(sb);
		return sb.toString();
	}

}
