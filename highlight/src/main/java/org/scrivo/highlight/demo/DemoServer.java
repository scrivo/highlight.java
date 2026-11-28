package org.scrivo.highlight.demo;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import org.scrivo.highlight.HighlightUtilities;
import org.scrivo.highlight.Highlighter;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * The demo of highlight.java, on the HTTP server of the JDK.
 * <p>
 * usage: {@code DemoServer [port]}, the port is 8080 by default.
 */
public class DemoServer {

	/** The response to a request. */
	record Response(int status, String contentType, byte[] body) {

		static Response html(String html) {
			return new Response(200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
		}

		static Response text(String text) {
			return new Response(200, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
		}

		static Response notFound() {
			return new Response(404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8));
		}
	}

	/** Thrown to answer with 404 Not Found. */
	static class NotFoundException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		NotFoundException(String message) {
			super(message);
		}
	}

	private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]*");

	private final HttpServer server;
	private final ExecutorService executor;
	private final DemoPages pages;

	/**
	 * Creates the server, it still has to be started.
	 *
	 * @param port the port, 0 picks a free one
	 */
	public DemoServer(int port) throws IOException {
		// registers all bundled languages; a single Highlighter serves all requests, as it
		// can be used by several threads at once as long as its options are not changed
		pages = new DemoPages(new Highlighter(), new Snippets());
		server = HttpServer.create(new InetSocketAddress(port), 0);
		server.createContext("/", this::handle);
		// the requests of the auto-detection page run in parallel
		executor = Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors()));
		server.setExecutor(executor);
	}

	public static void main(String[] args) throws IOException {
		int port = 8080;
		try {
			if (args.length > 1) {
				throw new IllegalArgumentException();
			}
			if (args.length == 1) {
				port = Integer.parseInt(args[0]);
			}
			if (port < 0 || port > 65535) {
				throw new IllegalArgumentException();
			}
		} catch (IllegalArgumentException e) { // also NumberFormatException
			System.err.println("usage: DemoServer [port], the port is 8080 by default");
			System.exit(2);
		}
		var server = new DemoServer(port);
		server.start();
		System.out.println("highlight.java demo at http://localhost:" + server.port() + "/");
	}

	public void start() {
		server.start();
	}

	public void stop() {
		server.stop(0);
		executor.shutdown();
	}

	public int port() {
		return server.getAddress().getPort();
	}

	private void handle(HttpExchange exchange) throws IOException {
		try (exchange) {
			Response response;
			try {
				response = "GET".equals(exchange.getRequestMethod())
						? route(exchange.getRequestURI().getPath())
						: new Response(405, "text/plain; charset=utf-8", "Method not allowed".getBytes(StandardCharsets.UTF_8));
			} catch (NotFoundException e) {
				response = Response.notFound();
			} catch (RuntimeException e) {
				e.printStackTrace();
				response = new Response(500, "text/plain; charset=utf-8", e.toString().getBytes(StandardCharsets.UTF_8));
			}
			exchange.getResponseHeaders().set("Content-Type", response.contentType());
			exchange.sendResponseHeaders(response.status(), response.body().length);
			exchange.getResponseBody().write(response.body());
		}
	}

	/** The response for the path of a request (decoded). */
	Response route(String path) {
		if (path.equals("/")) {
			return Response.html(pages.index());
		} else if (path.equals("/detect")) {
			return Response.html(pages.detect());
		} else if (path.startsWith("/detect/")) {
			return Response.html(pages.detection(path.substring("/detect/".length())));
		} else if (path.equals("/compare")) {
			return Response.html(pages.compare());
		} else if (path.equals("/line-numbers")) {
			return Response.html(pages.lineNumbers());
		} else if (path.equals("/example")) {
			return Response.html(pages.example());
		} else if (path.startsWith("/snippets/")) {
			return Response.text(pages.snippet(path.substring("/snippets/".length())));
		} else if (path.startsWith("/styles/")) {
			return style(path.substring("/styles/".length()));
		} else {
			return staticFile(path.substring(1));
		}
	}

	/** The stylesheets bundled with highlight.java, and the images some of them use, straight from the jar. */
	private static Response style(String file) {
		if (!NAME.matcher(file).matches()) {
			return Response.notFound();
		}
		if (file.endsWith(".css")) {
			try {
				return new Response(200, "text/css; charset=utf-8",
						HighlightUtilities.getStyleSheet(file).getBytes(StandardCharsets.UTF_8));
			} catch (IllegalArgumentException e) {
				return Response.notFound();
			}
		}
		// an image of a stylesheet, next to it in the jar
		var type = file.endsWith(".png") ? "image/png" : file.endsWith(".jpg") ? "image/jpeg" : null;
		var bytes = type == null ? null : resource(HighlightUtilities.class, "styles/" + file);
		return bytes == null ? Response.notFound() : new Response(200, type, bytes);
	}

	/** The files in {@code static/} of the demo, like highlight.js for the comparison page. */
	private static Response staticFile(String file) {
		var type = file.endsWith(".js") ? "text/javascript; charset=utf-8" : null;
		var bytes = type == null || !NAME.matcher(file).matches() ? null : resource(DemoServer.class, "/static/" + file);
		return bytes == null ? Response.notFound() : new Response(200, type, bytes);
	}

	/** A resource relative to a class, null when it does not exist. */
	static byte[] resource(Class<?> base, String name) {
		try (InputStream in = base.getResourceAsStream(name)) {
			return in == null ? null : in.readAllBytes();
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
