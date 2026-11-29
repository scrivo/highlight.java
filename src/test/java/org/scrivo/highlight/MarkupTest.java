package org.scrivo.highlight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The markup tests of highlight.js: each {@code markup/<language>/<name>.txt}
 * must highlight to {@code <name>.expect.txt}.
 */
class MarkupTest {

	/** [language, test name] pairs of tests that are known to fail. */
	private static final List<List<String>> ALLOWED_FAILURES = List.of();

	@TestFactory
	Stream<DynamicTest> markup() throws IOException {
		var root = TestData.dir("markup");
		List<Path> tests;
		try (var files = Files.walk(root)) {
			// like highlight.js, the tests are the files with the expected markup
			tests = files.filter(p -> p.toString().endsWith(".expect.txt")).sorted().toList();
		}
		return tests.stream().map(expected -> {
			var language = expected.getParent().getFileName().toString();
			var name = expected.getFileName().toString().replaceFirst("\\.expect\\.txt$", "");
			var test = expected.resolveSibling(name + ".txt");
			return DynamicTest.dynamicTest(language + "/" + name, () -> {
				if (MarkupTest.ALLOWED_FAILURES.contains(List.of(language, name))) {
					return;
				}
				var actual = new Highlighter().highlight(language, TestData.read(test));
				// the result has the language's own name, also for an alias like json5 (since
				// highlight.js 11.11.2), where highlight.js keeps the name it was given
				Assertions.assertEquals(Highlighter.getLanguage(language).getId(), actual.getLanguage());
				Assertions.assertEquals(TestData.read(expected).strip(), actual.getValue().strip(),
						"The \"" + name + "\" markup test failed for the \"" + language + "\" language");
			});
		});
	}

}
