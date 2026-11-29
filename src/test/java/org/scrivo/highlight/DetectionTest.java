package org.scrivo.highlight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The auto-detection tests of highlight.js: each file in
 * {@code detect/<language>/} must be detected as highlight.js detects it.
 * <p>
 * highlight.js no longer fails its tests on auto-detection (since 11.10.0) and
 * detects many samples as another language, so what it detects is generated
 * from its build into {@code detect.expect.txt}, by {@code tools/detect.js}:
 * the relevance of the best result and the languages with that relevance.
 * highlight.java may break a tie another way (xml first, see
 * {@link Highlighter#listBundledLanguages()}).
 */
class DetectionTest {

	/** A sample's best relevance, and the languages with it (first the one highlight.js picks). */
	private record Expected(double relevance, List<String> languages) {
	}

	@TestFactory
	Stream<DynamicTest> automaticDetection() throws IOException {
		var root = TestData.dir("detect");
		List<Path> tests;
		try (var files = Files.walk(root)) {
			tests = files.filter(Files::isRegularFile).sorted().toList();
		}
		var expectations = DetectionTest.expectations(TestData.read("detect.expect.txt"));

		var hl = new Highlighter();
		hl.setAutodetectLanguages(Highlighter.listBundledLanguages());

		return tests.stream().map(test -> {
			var name = root.relativize(test).toString().replace('\\', '/');
			return DynamicTest.dynamicTest(name, () -> {
				var expected = expectations.get(name);
				Assertions.assertNotNull(expected, "No expectation for " + name + ", run tools/process.sh");

				var actual = hl.highlightAuto(TestData.read(test));
				var language = actual.getLanguage().isEmpty() ? "plaintext" : actual.getLanguage();
				var secondBest = actual.getSecondBest();
				var message = String.format("highlight.js detects %s (%s); [1. %s (%s); 2. %s (%s)]",
						expected.languages().get(0), expected.relevance(), language, actual.getRelevance(),
						secondBest == null ? "" : secondBest.getLanguage(),
						secondBest == null ? 0 : secondBest.getRelevance());

				Assertions.assertEquals(expected.relevance(), actual.getRelevance(), 1e-9, message);
				Assertions.assertTrue(expected.languages().contains(language), message);
			});
		});
	}

	private static Map<String, Expected> expectations(String text) {
		Map<String, Expected> result = new HashMap<>();
		for (var line : text.split("\n")) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			var fields = line.trim().split(" ");
			result.put(fields[0], new Expected(Double.parseDouble(fields[1]),
					Arrays.asList(fields).subList(2, fields.length)));
		}
		return result;
	}
}
