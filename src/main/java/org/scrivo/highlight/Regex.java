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

/**
 * Helpers to build regular expressions from parts (regex.js of highlight.js).
 * The parts are regular expression sources, in JavaScript syntax.
 */
public final class Regex {

	private Regex() {
	}

	/** The parts joined together. */
	public static String concat(String... parts) {
		var sb = new StringBuilder();
		for (String part : parts) {
			if (part != null) {
				sb.append(part);
			}
		}
		return sb.toString();
	}

	/** A positive lookahead: {@code (?=re)}. */
	public static String lookahead(String re) {
		return Regex.concat("(?=", re, ")");
	}

	/** A non-capturing group that matches any number of times: {@code (?:re)*}. */
	public static String anyNumberOfTimes(String re) {
		return Regex.concat("(?:", re, ")*");
	}

	/**
	 * A regex that matches the text literally, {@code escape(value)} in
	 * highlight.js.
	 */
	public static String escape(String value) {
		return value.replaceAll("[-/\\\\^$*+?.()|\\[\\]{}]", "\\\\$0");
	}

	/** An optional non-capturing group: {@code (?:re)?}. */
	public static String optional(String re) {
		return Regex.concat("(?:", re, ")?");
	}

	/**
	 * A non-capturing group that matches any of the alternatives:
	 * {@code (?:a|b|c)}.
	 */
	public static String either(String... alternatives) {
		return Regex.either(false, alternatives);
	}

	/**
	 * A group that matches any of the alternatives, {@code either(...args,
	 * {capture})} in highlight.js.
	 *
	 * @param capture whether the group is a capturing group: {@code (a|b|c)}
	 *                instead of {@code (?:a|b|c)}
	 */
	public static String either(boolean capture, String... alternatives) {
		var sb = new StringBuilder(capture ? "(" : "(?:");
		for (var i = 0; i < alternatives.length; i++) {
			if (i > 0) {
				sb.append('|');
			}
			if (alternatives[i] != null) {
				sb.append(alternatives[i]);
			}
		}
		return sb.append(')').toString();
	}

}
