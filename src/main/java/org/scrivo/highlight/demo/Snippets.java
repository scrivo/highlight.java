package org.scrivo.highlight.demo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.scrivo.highlight.Highlighter;

/**
 * The sample snippet of each language, in {@code snippets/<language>.txt} next
 * to this class: the {@code detect/<language>/default.txt} files of the
 * auto-detection tests of highlight.js, copied by {@code tools/process.sh}.
 */
public class Snippets {

	private final List<String> languages = Highlighter.listBundledLanguages().stream()
			.filter(language -> Snippets.class.getResource(name(language)) != null)
			.sorted()
			.toList();

	/** The languages with a snippet, sorted by name. */
	public List<String> languages() {
		return languages;
	}

	/** The snippet of a language, empty for unknown languages. */
	public Optional<String> snippet(String language) {
		// only known languages, the name is used in a resource path
		if (!languages.contains(language)) {
			return Optional.empty();
		}
		try (InputStream in = Snippets.class.getResourceAsStream(name(language))) {
			return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String name(String language) {
		return "snippets/" + language + ".txt";
	}
}
