package org.scrivo.highlight.demo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

class CodeServerTest {

	private static final String SECRET = "the secret outside the root";

	@TempDir
	static Path temp;

	private static HttpServer server;

	/**
	 * temp/outside/secret.txt is outside the root, temp/root is served:
	 *
	 * <pre>
	 * root/Hello.java
	 * root/sub/hello.py
	 * root/sub/up      -> ..                 (inside the root)
	 * root/sub/escape  -> ../../outside      (outside the root)
	 * root/out         -> temp/outside       (outside the root)
	 * root/self        -> .                  (the root itself)
	 * </pre>
	 */
	@BeforeAll
	static void start() throws IOException {
		var outside = Files.createDirectories(CodeServerTest.temp.resolve("outside"));
		Files.writeString(outside.resolve("secret.txt"), CodeServerTest.SECRET);
		var root = Files.createDirectories(CodeServerTest.temp.resolve("root"));
		Files.writeString(root.resolve("Hello.java"), "class Hello {}");
		Files.writeString(root.resolve("{code}<b>.txt"), "text");
		var sub = Files.createDirectories(root.resolve("sub"));
		Files.writeString(sub.resolve("hello.py"), "print('hello')");
		Files.createSymbolicLink(sub.resolve("up"), Path.of(".."));
		Files.createSymbolicLink(sub.resolve("escape"), Path.of("..", "..", "outside"));
		Files.createSymbolicLink(root.resolve("out"), outside);
		Files.createSymbolicLink(root.resolve("self"), Path.of("."));

		CodeServerTest.server = new CodeServer(root, "default").create(0);
		CodeServerTest.server.start();
	}

	@AfterAll
	static void stop() {
		CodeServerTest.server.stop(0);
	}

	/** A raw request, so that the path reaches the server exactly as given. */
	private static String[] get(String path) throws IOException {
		try (var socket = new Socket(InetAddress.getLoopbackAddress(), CodeServerTest.server.getAddress().getPort())) {
			socket.getOutputStream().write(("GET " + path + " HTTP/1.0\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
			var response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			var status = response.substring("HTTP/1.1 ".length(), "HTTP/1.1 ".length() + 3);
			return new String[] { status, response.substring(response.indexOf("\r\n\r\n") + 4) };
		}
	}

	private static String getOk(String path) throws IOException {
		var response = CodeServerTest.get(path);
		Assertions.assertEquals("200", response[0], path);
		return response[1];
	}

	@Test
	void indexHasTheTwoFrames() throws IOException {
		var body = CodeServerTest.getOk("/");
		Assertions.assertTrue(body.contains("<iframe id='list' name='list' src='/list/'>"));
		Assertions.assertTrue(body.contains("<iframe id='code' name='code' src='/view/'>"));
	}

	@Test
	void rootListingHasNoParent() throws IOException {
		var body = CodeServerTest.getOk("/list/");
		Assertions.assertFalse(body.contains(">..<"), body);
		Assertions.assertTrue(body.contains("href='/list/sub'"));
		Assertions.assertTrue(body.contains("href='/view/Hello.java' target='code'"));
		// links that lead outside the root are left out
		Assertions.assertFalse(body.contains("out"), body);
		// the root, also when reached in another way, has no parent either
		for (var path : new String[] { "/list", "/list/.", "/list/sub/..", "/list/self", "/list/sub/up" }) {
			Assertions.assertFalse(CodeServerTest.getOk(path).contains(">..<"), path);
		}
	}

	@Test
	void subdirectoryListingHasParent() throws IOException {
		var body = CodeServerTest.getOk("/list/sub");
		Assertions.assertTrue(body.contains("<a href='/list/'>..</a>"), body);
		Assertions.assertTrue(body.contains("href='/view/sub/hello.py'"));
		Assertions.assertFalse(body.contains("escape"), body);
	}

	@Test
	void viewHighlightsAFile() throws IOException {
		var body = CodeServerTest.getOk("/view/Hello.java");
		Assertions.assertTrue(body.contains("<code class='hljs java'>"), body);
		Assertions.assertTrue(body.contains("<span class=\"hljs-keyword\">class</span>"), body);
		Assertions.assertTrue(CodeServerTest.getOk("/view/").contains("Select a file on the left."));
	}

	@Test
	void cannotBreakOutOfTheRoot() throws IOException {
		var secret = CodeServerTest.temp.resolve("outside").resolve("secret.txt").toString();
		for (var path : new String[] { "/list/..", "/list/../", "/list/%2e%2e", "/list/%2E%2E/outside",
				"/view/../outside/secret.txt", "/view/%2e%2e/outside/secret.txt", "/view/..%2foutside%2fsecret.txt",
				"/view/sub/../../outside/secret.txt", "/view/sub/%2e%2e/%2e%2e/outside/secret.txt", "/view/" + secret,
				"/view/" + secret.replace("/", "%2f"), "/list/out", "/view/out/secret.txt", "/list/sub/escape",
				"/view/sub/escape/secret.txt", "/view/a%00b", }) {
			var response = CodeServerTest.get(path);
			Assertions.assertEquals("404", response[0], path);
			Assertions.assertFalse(response[1].contains(CodeServerTest.SECRET), path);
		}
	}

	@Test
	void namesAreEscapedAndNotFilledIn() throws IOException {
		var list = CodeServerTest.getOk("/list/");
		Assertions.assertTrue(list.contains("href='/view/%7Bcode%7D%3Cb%3E.txt' target='code'>{code}&lt;b&gt;.txt</a>"),
				list);
		var view = CodeServerTest.getOk("/view/%7Bcode%7D%3Cb%3E.txt");
		// the {code} in the title stays, the code is filled in once
		Assertions.assertTrue(view.contains("<title>/{code}&lt;b&gt;.txt</title>"), view);
		Assertions.assertEquals(1, view.split("<pre><code", -1).length - 1, view);
	}

	@Test
	void unknownPages() throws IOException {
		Assertions.assertEquals("404", CodeServerTest.get("/nope")[0]);
		Assertions.assertEquals("404", CodeServerTest.get("/view/sub")[0]); // a directory is not a file
		Assertions.assertEquals("404", CodeServerTest.get("/list/Hello.java")[0]); // a file is not a directory
	}
}
