package org.scrivo.highlight.demo;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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

	private final HttpServer server;
	private final ExecutorService executor;
	private final DemoPages pages;

	/**
	 * Creates the server, it still has to be started.
	 *
	 * @param port the port, 0 picks a free one
	 */
	public DemoServer(int port) throws IOException {
		// registers all bundled languages; a single Highlighter serves all requests, as
		// it
		// can be used by several threads at once as long as its options are not changed
		this.pages = new DemoPages(new Highlighter(), new Snippets());
		this.server = HttpServer.create(new InetSocketAddress(port), 0);
		this.server.createContext("/", this::handle);
		// the requests of the auto-detection page run in parallel
		this.executor = Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors()));
		this.server.setExecutor(this.executor);
	}

	public static void main(String[] args) throws IOException {
		var port = 8080;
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
		this.server.start();
	}

	public void stop() {
		this.server.stop(0);
		this.executor.shutdown();
	}

	public int port() {
		return this.server.getAddress().getPort();
	}

	private void handle(HttpExchange exchange) throws IOException {
		try (exchange) {
			Response response;
			try {
				response = "GET".equals(exchange.getRequestMethod()) ? this.route(exchange.getRequestURI().getPath())
						: new Response(405, "text/plain; charset=utf-8",
								"Method not allowed".getBytes(StandardCharsets.UTF_8));
			} catch (NotFoundException e) {
				response = Response.notFound();
			} catch (RuntimeException e) {
				e.printStackTrace();
				response = new Response(500, "text/plain; charset=utf-8",
						e.toString().getBytes(StandardCharsets.UTF_8));
			}
			exchange.getResponseHeaders().set("Content-Type", response.contentType());
			exchange.sendResponseHeaders(response.status(), response.body().length);
			exchange.getResponseBody().write(response.body());
		}
	}

	/** The response for the path of a request (decoded). */
	Response route(String path) {
		if ("/".equals(path)) {
			return Response.html(this.pages.index());
		} else if ("/detect".equals(path)) {
			return Response.html(this.pages.detect());
		} else if (path.startsWith("/detect/")) {
			return Response.html(this.pages.detection(path.substring("/detect/".length())));
		} else if ("/compare".equals(path)) {
			return Response.html(this.pages.compare());
		} else if ("/line-numbers".equals(path)) {
			return Response.html(this.pages.lineNumbers());
		} else if ("/example".equals(path)) {
			return Response.html(this.pages.example());
		} else if (path.startsWith("/snippets/")) {
			return Response.text(this.pages.snippet(path.substring("/snippets/".length())));
		} else {
			return Response.notFound();
		}
	}

	/** A resource relative to a class, null when it does not exist. */
	static byte[] resource(Class<?> base, String name) {
		try (var in = base.getResourceAsStream(name)) {
			return in == null ? null : in.readAllBytes();
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

}
