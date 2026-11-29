package org.scrivo.highlight.demo;

import java.util.List;
import java.util.Map;

import org.scrivo.highlight.HighlightUtilities;

/**
 * The pages of the {@link CodeServer}. They only render: the values are
 * computed by the server, and are escaped here, except highlighted code, which
 * is HTML already.
 */
class CodePages {

	/** An entry of a directory listing. */
	record Entry(String name, String url, boolean directory) {
	}

	private final String viewHead;

	/** @param style the stylesheet for the code */
	CodePages(String style) {
		var bg = HighlightUtilities.getThemeBackgroundColor(style);
		var dark = 0.299 * bg[0] + 0.587 * bg[1] + 0.114 * bg[2] < 128;
		this.viewHead = Html.fill("""
				<link rel="stylesheet" href="{cdn}/styles/{style}.min.css">
				<style>
					body { margin: 0; background: rgb({r},{g},{b}); color: {color}; }
					.header { font: 13px sans-serif; padding: 0.5em 1em; border-bottom: 1px solid {border}; }
					.language { opacity: 0.6; margin-left: 1em; }
					.message { font: 14px sans-serif; padding: 0 1em; }
					pre { margin: 0; }
					pre code.hljs { display: block; padding: 1em; overflow-x: visible; font-size: 13px; }
				</style>
				""",
				Map.of("cdn", Html.HLJS_CDN, "style", Html.escape(style), "r", String.valueOf(bg[0]), "g",
						String.valueOf(bg[1]), "b", String.valueOf(bg[2]), "color", dark ? "#ddd" : "#333", "border",
						dark ? "#555" : "#ccc"));
	}

	/** The page with the listing on the left and the code on the right. */
	String index(String title, String listUrl, String viewUrl) {
		return CodePages.page(title, """
				<style>
					html, body { height: 100%; margin: 0; }
					body { display: flex; }
					iframe { border: 0; height: 100%; }
					#list { width: 25%; min-width: 12em; border-right: 1px solid #ccc; }
					#code { flex: 1; }
				</style>
				""", Html.fill("""
				<iframe id='list' name='list' src='{listUrl}'></iframe>
				<iframe id='code' name='code' src='{viewUrl}'></iframe>
				""", Map.of("listUrl", Html.escape(listUrl), "viewUrl", Html.escape(viewUrl))));
	}

	/**
	 * The listing of a directory: directories open in the same frame, files in the
	 * frame on the right.
	 *
	 * @param parentUrl the url of the parent directory, null for the root
	 *                  directory, that has no parent to go to
	 */
	String list(String title, String parentUrl, List<Entry> entries) {
		var items = new StringBuilder();
		if (parentUrl != null) {
			items.append(
					Html.fill("<li class='dir'><a href='{url}'>..</a></li>\n", Map.of("url", Html.escape(parentUrl))));
		}
		for (var entry : entries) {
			var values = Map.of("url", Html.escape(entry.url()), "name", Html.escape(entry.name()));
			items.append(entry.directory() ? Html.fill("<li class='dir'><a href='{url}'>{name}/</a></li>\n", values)
					: Html.fill("<li><a href='{url}' target='code'>{name}</a></li>\n", values));
		}

		var head = """
				<style>
					body { font: 14px sans-serif; margin: 0.5em; }
					h1 { font-size: 1em; word-break: break-all; }
					ul { list-style: none; padding: 0; margin: 0; }
					li { padding: 1px 0; white-space: nowrap; }
					a { color: inherit; text-decoration: none; }
					a:hover { text-decoration: underline; }
					li.dir { font-weight: bold; }
					a.selected { background: #def; }
				</style>
				<script>
					// mark the file that is shown in the frame on the right
					document.addEventListener('click', e => {
						const a = e.target.closest('a[target=code]');
						if (!a) return;
						document.querySelectorAll('a.selected').forEach(s => s.classList.remove('selected'));
						a.classList.add('selected');
					});
				</script>
				""";
		return CodePages.page(title, head, Html.fill("""
				<h1>{title}</h1>
				<ul>
				{items}</ul>
				""", Map.of("title", Html.escape(title), "items", items.toString())));
	}

	/** The frame on the right before a file is selected. */
	String emptyView() {
		return CodePages.page("highlight.java", this.viewHead, "<p class='message'>Select a file on the left.</p>\n");
	}

	/** A file that is not shown, with the reason. */
	String message(String title, String message) {
		return CodePages.page(title, this.viewHead, Html.fill("""
				<div class='header'>{title}</div>
				<p class='message'>{message}</p>
				""", Map.of("title", Html.escape(title), "message", Html.escape(message))));
	}

	/**
	 * A highlighted file.
	 *
	 * @param language the language of the code, the CSS class of its block
	 * @param label    the language as shown, like {@code "awk (detected)"}
	 * @param code     the highlighted code (HTML)
	 */
	String code(String title, String language, String label, String code) {
		return CodePages.page(title, this.viewHead, Html.fill("""
				<div class='header'>{title} <span class='language'>{label}</span></div>
				<pre><code class='hljs {language}'>{code}</code></pre>
				""", Map.of("title", Html.escape(title), "label", Html.escape(label), "language", Html.escape(language),
				"code", code)));
	}

	String notFound(String path) {
		return CodePages.page("Not found", "",
				Html.fill("<p>Not found: {path}</p>\n", Map.of("path", Html.escape(path))));
	}

	String error(String message) {
		return CodePages.page("Error", "", Html.fill("<p>{message}</p>\n", Map.of("message", Html.escape(message))));
	}

	private static String page(String title, String head, String body) {
		return Html.fill("""
				<!DOCTYPE html>
				<html>
				<head>
				<meta charset='utf-8'>
				<title>{title}</title>
				{head}</head>
				<body>
				{body}</body>
				</html>
				""", Map.of("title", Html.escape(title), "head", head, "body", body));
	}

}
