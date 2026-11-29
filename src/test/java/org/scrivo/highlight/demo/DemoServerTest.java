package org.scrivo.highlight.demo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.scrivo.highlight.Highlighter;
import org.scrivo.highlight.languages.Registry;

class DemoServerTest {

	private static DemoServer server;
	private static final HttpClient client = HttpClient.newHttpClient();

	@BeforeAll
	static void start() throws IOException {
		DemoServerTest.server = new DemoServer(0);
		DemoServerTest.server.start();
	}

	@AfterAll
	static void stop() {
		DemoServerTest.server.stop();
	}

	private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
		return DemoServerTest.client.send(
				HttpRequest.newBuilder(URI.create("http://localhost:" + DemoServerTest.server.port() + path)).build(),
				HttpResponse.BodyHandlers.ofString());
	}

	private static String getOk(String path, String contentType) throws IOException, InterruptedException {
		var response = DemoServerTest.get(path);
		Assertions.assertEquals(200, response.statusCode(), path);
		var actual = response.headers().firstValue("Content-Type").orElse("");
		Assertions.assertTrue(actual.startsWith(contentType), path + ": " + actual);
		return response.body();
	}

	private static void assertContains(String body, String... expected) {
		for (var s : expected) {
			Assertions.assertTrue(body.contains(s), () -> "missing: " + s);
		}
	}

	@Test
	void index() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/", "text/html"), "highlight.java demo",
				"supports " + Highlighter.listBundledLanguages().size() + " languages");
	}

	@Test
	void detectListsAllLanguages() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/detect", "text/html"), "<iframe src=\"/detect/java\"",
				"value=\"monokai\"");
	}

	@Test
	void detection() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/detect/python", "text/html"), "Result: Passed",
				"<span class=\"hljs-keyword\">");
	}

	@Test
	void unknownLanguage() throws Exception {
		Assertions.assertEquals(404, DemoServerTest.get("/detect/no-such-language").statusCode());
		Assertions.assertEquals(404, DemoServerTest.get("/snippets/..%2F..%2Fapplication.properties").statusCode());
		Assertions.assertEquals(404, DemoServerTest.get("/nope").statusCode());
	}

	@Test
	void compare() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/compare", "text/html"), "<td class=\"signal\">xml</td>",
				"<span class=\"hljs-tag\">", "highlight.js " + Registry.HIGHLIGHT_JS_VERSION + " in your browser");
	}

	@Test
	void lineNumbers() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/line-numbers", "text/html"), "data-line-number=\"1\"");
	}

	@Test
	void exampleShowsItsOwnTemplate() throws Exception {
		DemoServerTest.assertContains(DemoServerTest.getOk("/example", "text/html"), "<code class=\"hljs xml\">",
				"<span class=\"hljs-tag\">",
				// the template source is shown, not rendered
				"{code}");
	}

	@Test
	void rawSnippet() throws Exception {
		DemoServerTest.getOk("/snippets/java", "text/plain");
	}

	@Test
	void highlightJsAndStylesheetsFromTheCdn() throws Exception {
		var cdn = "https://cdnjs.cloudflare.com/ajax/libs/highlight.js/" + Registry.HIGHLIGHT_JS_VERSION;
		DemoServerTest.assertContains(DemoServerTest.getOk("/", "text/html"),
				"href=\"" + cdn + "/styles/default.min.css\"");
		DemoServerTest.assertContains(DemoServerTest.getOk("/detect", "text/html"),
				"'" + cdn + "/styles/' + this.stylesheet.value + '.min.css'");
		DemoServerTest.assertContains(DemoServerTest.getOk("/detect/java", "text/html"),
				"href=\"" + cdn + "/styles/default.min.css\"");
		DemoServerTest.assertContains(DemoServerTest.getOk("/compare", "text/html"),
				"<script src=\"" + cdn + "/highlight.min.js\"></script>",
				"<script src=\"" + cdn + "/languages/java.min.js\"></script>",
				"<script src=\"" + cdn + "/languages/1c.min.js\"></script>");
		// nothing of highlight.js is served by the demo itself
		Assertions.assertEquals(404, DemoServerTest.get("/highlight.pack.js").statusCode());
		Assertions.assertEquals(404, DemoServerTest.get("/styles/default.css").statusCode());
	}
}
