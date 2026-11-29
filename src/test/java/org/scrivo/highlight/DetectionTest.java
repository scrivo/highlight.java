package org.scrivo.highlight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The auto-detection tests of highlight.js: each file in
 * {@code detect/<language>/} must be detected as that language.
 */
class DetectionTest {

	/**
	 * Samples highlight.js itself no longer detects as their language, with the
	 * language it detects instead (since 11.10.0, which disabled its detection
	 * test): these must be detected the same. The xml samples are not among them,
	 * as xml wins ties here (see {@link Highlighter#listBundledLanguages()}).
	 */
	private static final Map<String, String> AS_HIGHLIGHT_JS = Map.of(
			// the larger GML keyword list of highlight.js 11.10.0
			"javascript/sample1.txt", "gml",
			"vala/default.txt", "csharp",
			// the new nix grammar of highlight.js 11.11.0
			"smalltalk/default.txt", "nix",
			// the flexible spacing of sql keyword combinations in highlight.js 11.11.0
			"sql/default.txt", "pgsql",
			// json5 is an alias of json (since highlight.js 11.11.2), which detection
			// never gives; highlight.js 11.11.2 detects its sample as pgsql
			"json5/default.txt", "pgsql");

	@TestFactory
	Stream<DynamicTest> automaticDetection() throws IOException {
		var root = TestData.dir("detect");
		List<Path> tests;
		try (var files = Files.walk(root)) {
			tests = files.filter(Files::isRegularFile).sorted().toList();
		}

		var hl = new Highlighter();
		hl.setAutodetectLanguages(Highlighter.listBundledLanguages());

		return tests.stream().map(test -> {
			var language = root.relativize(test).getName(0).toString();
			var name = root.relativize(test).toString().replace('\\', '/');
			var expected = AS_HIGHLIGHT_JS.getOrDefault(name, language);
			return DynamicTest.dynamicTest(name, () -> {
				var actual = hl.highlightAuto(TestData.read(test));
				var secondBest = actual.getSecondBest();
				var message = String.format("Expected language: %s; [1. %s (%s); 2. %s (%s)]", language,
						actual.getLanguage(), actual.getRelevance(), secondBest == null ? "" : secondBest.getLanguage(),
						secondBest == null ? 0 : secondBest.getRelevance());

				// like highlight.js, only the languages that take part in auto-detection
				Assumptions.assumeFalse(Highlighter.getLanguage(language).isDisableAutodetect(),
						"The '" + language + "' language is excluded from auto-detection: " + message);
				Assertions.assertEquals(expected, actual.getLanguage(), message);
			});
		});
	}
}
