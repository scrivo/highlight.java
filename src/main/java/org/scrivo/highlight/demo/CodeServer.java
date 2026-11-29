/* Copyright (c)
 * - 2013-2026, Geert Bergman (geert@scrivo.nl), highlight.php, highlight.java
 * - 2014       Daniel Lynge, highlight.php (contributor)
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

package org.scrivo.highlight.demo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.scrivo.highlight.HighlightResult;
import org.scrivo.highlight.Highlighter;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A small web server that shows the files of a directory, highlighted with
 * highlight.java.
 * <p>
 * The base url opens a page with two frames: the directory listing on the left
 * and the highlighted contents of the file selected there on the right.
 * <ul>
 * <li>{@code /}: the page with the frames</li>
 * <li>{@code /list/<path>}: the listing of a directory</li>
 * <li>{@code /view/<path>}: the highlighted contents of a file</li>
 * </ul>
 * The server only listens on the loopback address, as it shows every file below
 * the directory. Nothing above the directory can be reached: not with
 * {@code ..} in the url, nor through symbolic links.
 * <p>
 * usage: {@code CodeServer [port] [directory]}, the port is 8080 by default and
 * the directory the one the server was started from.
 */
public class CodeServer {

	private static final String LIST = "/list/";
	private static final String VIEW = "/view/";

	/** Larger files are not highlighted. */
	private static final long MAX_HIGHLIGHT_SIZE = 2_000_000;
	/**
	 * Larger files of an unknown language are not auto-detected (auto-detection
	 * tries all languages).
	 */
	private static final long MAX_AUTODETECT_SIZE = 100_000;

	private final Path rootDir;
	private final CodePages pages;
	private final Highlighter highlighter = new Highlighter();

	/**
	 * @param rootDir the directory to show
	 * @param style   the stylesheet for the code
	 * @throws IllegalArgumentException when there is no such stylesheet
	 */
	public CodeServer(Path rootDir, String style) throws IOException {
		this.rootDir = rootDir.toRealPath();
		this.pages = new CodePages(style);
	}

	public static void main(String[] args) throws IOException {
		var port = 8080;
		var dir = Path.of("");
		try {
			if (args.length > 2) {
				throw new IllegalArgumentException();
			}
			var next = 0;
			// the port is optional: a single argument that is not a number is the directory
			if (next < args.length && (args.length == 2 || args[next].matches("\\d+"))) {
				port = Integer.parseInt(args[next++]);
				if (port > 65535) {
					throw new IllegalArgumentException();
				}
			}
			if (next < args.length) {
				dir = Path.of(args[next]);
			}
			if (!Files.isDirectory(dir)) {
				System.err.println("Not a directory: " + dir.toAbsolutePath());
				System.exit(2);
			}
		} catch (IllegalArgumentException e) { // also NumberFormatException and InvalidPathException
			System.err.println("usage: CodeServer [port] [directory], the port is 8080 by default and the directory"
					+ " the one the server was started from");
			System.exit(2);
		}

		var codeServer = new CodeServer(dir, "default");
		var server = codeServer.create(port);
		server.start();
		System.out.println(
				"Serving " + codeServer.rootDir + " at http://localhost:" + server.getAddress().getPort() + "/");
	}

	/** Creates the server, it still has to be started. Port 0 picks a free port. */
	public HttpServer create(int port) throws IOException {
		var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
		server.createContext("/", this::handle);
		return server;
	}

	private void handle(HttpExchange exchange) throws IOException {
		try (exchange) {
			var uriPath = exchange.getRequestURI().getPath();
			String html;
			if ("/".equals(uriPath)) {
				html = this.pages.index(this.rootDir.getFileName() + " - highlight.java", CodeServer.LIST,
						CodeServer.VIEW);
			} else if (uriPath.startsWith(CodeServer.LIST) || "/list".equals(uriPath)) {
				var dir = this.resolve(uriPath, CodeServer.LIST);
				html = dir != null && Files.isDirectory(dir) ? this.listPage(dir) : null;
			} else if (uriPath.startsWith(CodeServer.VIEW) || "/view".equals(uriPath)) {
				var file = this.resolve(uriPath, CodeServer.VIEW);
				html = file == null ? null
						: file.equals(this.rootDir) ? this.pages.emptyView()
								: Files.isRegularFile(file) ? this.viewPage(file) : null;
			} else {
				html = null;
			}
			if (html == null) {
				CodeServer.send(exchange, 404, this.pages.notFound(uriPath));
			} else {
				CodeServer.send(exchange, 200, html);
			}
		} catch (IOException | RuntimeException e) {
			e.printStackTrace();
			try {
				CodeServer.send(exchange, 500, this.pages.error(e.toString()));
			} catch (IOException | RuntimeException ignored) {
				// the response was already (partly) sent
			}
		}
	}

	private static void send(HttpExchange exchange, int status, String html) throws IOException {
		var bytes = html.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
	}

	/**
	 * The file or directory that an url path refers to, as a real path (without
	 * symbolic links), null when it is outside the root directory or does not
	 * exist.
	 */
	private Path resolve(String uriPath, String prefix) {
		var relative = uriPath.length() > prefix.length() ? uriPath.substring(prefix.length()) : "";
		try {
			// an absolute path would replace the root directory, .. would climb out of it
			var path = this.rootDir.resolve(relative).normalize();
			if (!path.startsWith(this.rootDir) || !Files.exists(path)) {
				return null;
			}
			// symbolic links must not lead outside the root directory either
			var real = path.toRealPath();
			return real.startsWith(this.rootDir) ? real : null;
		} catch (InvalidPathException | IOException e) {
			return null;
		}
	}

	/** The url of a file or directory, with each part of its path encoded. */
	private String url(String prefix, Path path) {
		var sb = new StringBuilder(prefix);
		var relative = this.rootDir.relativize(path);
		for (var i = 0; i < relative.getNameCount(); i++) {
			var name = relative.getName(i).toString();
			if (name.isEmpty()) {
				continue;
			}
			if (sb.length() > prefix.length()) {
				sb.append('/');
			}
			sb.append(URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"));
		}
		return sb.toString();
	}

	private String displayName(Path path) {
		return "/" + this.rootDir.relativize(path).toString().replace('\\', '/');
	}

	// ---- pages, rendered by CodePages

	private String listPage(Path dir) throws IOException {
		List<Path> paths = new ArrayList<>();
		try (var stream = Files.newDirectoryStream(dir)) {
			for (var path : stream) {
				// leave out symbolic links that lead outside the root directory
				try {
					if (path.toRealPath().startsWith(this.rootDir)) {
						paths.add(path);
					}
				} catch (IOException e) {
					// a broken link
				}
			}
		}
		// directories first, then by name
		paths.sort(Comparator.comparing((Path p) -> !Files.isDirectory(p))
				.thenComparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

		List<CodePages.Entry> entries = new ArrayList<>();
		for (var path : paths) {
			var directory = Files.isDirectory(path);
			entries.add(new CodePages.Entry(path.getFileName().toString(),
					this.url(directory ? CodeServer.LIST : CodeServer.VIEW, path), directory));
		}
		// the root directory has no parent to go to
		var parentUrl = dir.equals(this.rootDir) ? null : this.url(CodeServer.LIST, dir.getParent());
		return this.pages.list(this.displayName(dir), parentUrl, entries);
	}

	private String viewPage(Path file) throws IOException {
		var title = this.displayName(file);
		var size = Files.size(file);
		if (size > CodeServer.MAX_HIGHLIGHT_SIZE) {
			return this.pages.message(title, "This file is too large to show (" + size + " bytes).");
		}
		var bytes = Files.readAllBytes(file);
		if (CodeServer.isBinary(bytes)) {
			return this.pages.message(title, "This is a binary file.");
		}
		var code = new String(bytes, StandardCharsets.UTF_8);

		var language = CodeServer.languageOf(file);
		HighlightResult result;
		if (language != null) {
			result = this.highlighter.highlight(language, code);
		} else if (size <= CodeServer.MAX_AUTODETECT_SIZE) {
			result = this.highlighter.highlightAuto(code);
		} else {
			result = null;
		}

		var languageName = result == null || result.getLanguage().isEmpty() ? "plaintext" : result.getLanguage();
		var value = result == null ? Html.escape(code) : result.getValue();
		var detected = language == null && result != null && !result.getLanguage().isEmpty();
		return this.pages.code(title, languageName, languageName + (detected ? " (detected)" : ""), value);
	}

	// ---- helpers

	/**
	 * The language of a file, from its extension or its name (like Makefile), null
	 * when unknown.
	 */
	static String languageOf(Path file) {
		var name = file.getFileName().toString();
		var dot = name.lastIndexOf('.');
		if (dot >= 0 && dot < name.length() - 1 && Highlighter.getLanguage(name.substring(dot + 1)) != null) {
			return name.substring(dot + 1);
		}
		return Highlighter.getLanguage(name) != null ? name : null;
	}

	/** Whether the start of a file contains a NUL byte, as text files don't. */
	static boolean isBinary(byte[] bytes) {
		for (var i = 0; i < Math.min(bytes.length, 8000); i++) {
			if (bytes[i] == 0) {
				return true;
			}
		}
		return false;
	}

}
