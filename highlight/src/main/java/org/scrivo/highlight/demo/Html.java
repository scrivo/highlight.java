package org.scrivo.highlight.demo;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** HTML helpers for the pages of the demos. */
final class Html {

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)\\}");

	private Html() {
	}

	/** Escapes text for use in HTML, in element content as well as in quoted attribute values. */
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
	 * Fills in the {@code {name}} placeholders of a template in a single pass, so
	 * a value that contains a placeholder (like a file called
	 * {@code {code}.txt}) is not filled in again. Unknown placeholders, and
	 * braces in CSS and JavaScript, stay as they are.
	 */
	static String fill(String template, Map<String, String> values) {
		Matcher m = PLACEHOLDER.matcher(template);
		var sb = new StringBuilder();
		while (m.find()) {
			var value = values.get(m.group(1));
			m.appendReplacement(sb, Matcher.quoteReplacement(value != null ? value : m.group()));
		}
		m.appendTail(sb);
		return sb.toString();
	}
}
