package org.scrivo.highlight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
			return DynamicTest.dynamicTest(root.relativize(test).toString(), () -> {
				var actual = hl.highlightAuto(TestData.read(test));
				var secondBest = actual.getSecondBest();
				var message = String.format("Expected language: %s; [1. %s (%d%%); 2. %s (%d%%)]", language,
						actual.getLanguage(), actual.getRelevance(), secondBest == null ? "" : secondBest.getLanguage(),
						secondBest == null ? 0 : secondBest.getRelevance());

				// like highlight.js, only the languages that take part in auto-detection
				Assumptions.assumeFalse(Highlighter.getLanguage(language).isDisableAutodetect(),
						"The '" + language + "' language is excluded from auto-detection: " + message);
				Assertions.assertEquals(language, actual.getLanguage(), message);
			});
		});
	}
}
