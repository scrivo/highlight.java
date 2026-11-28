package org.scrivo.highlight.demo;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.scrivo.highlight.HighlightUtilities;
import org.scrivo.highlight.Highlighter;
import org.scrivo.highlight.demo.DemoServer.NotFoundException;
import org.scrivo.highlight.languages.Registry;

/**
 * The demo pages, the counterparts of the demo pages of highlight.php. The
 * templates are filled in with {@link Html#fill}, values are escaped with
 * {@link Html#escape}, except highlighted code, which is HTML already.
 */
class DemoPages {

	private final Highlighter highlighter;
	private final Snippets snippets;

	DemoPages(Highlighter highlighter, Snippets snippets) {
		this.highlighter = highlighter;
		this.snippets = snippets;
	}

	String index() {
		return DemoPages.layout("highlight.java demo", "",
				Html.fill(
						"""
								<h1>highlight.java demo</h1>

								<p>
									<a href="https://github.com/scrivo/highlight.java">highlight.java</a> is a server-side syntax highlighter
									written in Java, a port of <a href="https://highlightjs.org">highlight.js</a>. This demo runs on the
									HTTP server of the JDK, without a framework, and uses highlight.java as any application would: a single
									<code>Highlighter</code> serves all requests.
								</p>

								<p>
									highlight.java supports {languageCount} languages. The sample snippets come from the auto-detection tests
									of highlight.js, which have a snippet for {snippetCount} of them.
								</p>

								<ul>
									<li>
										<a href="/detect">Auto-detection</a>: the language of each snippet is detected by highlighting it with
										every language.
									</li>
									<li>
										<a href="/compare">Comparison with highlight.js</a>: each snippet highlighted by highlight.java next to
										the same snippet highlighted by highlight.js in your browser.
									</li>
									<li>
										<a href="/line-numbers">Line numbers</a>: highlighted code split into lines with
										<code>HighlightUtilities.splitCodeIntoArray()</code>.
									</li>
									<li><a href="/example">Example</a>: the simplest use of highlight.java.</li>
								</ul>
								""",
						Map.of("languageCount", String.valueOf(Highlighter.listBundledLanguages().size()),
								"snippetCount", String.valueOf(this.snippets.languages().size()))));
	}

	/** Auto-detection of all languages (demo.php). */
	String detect() {
		List<String> styles = new ArrayList<>(HighlightUtilities.getAvailableStyleSheets());
		Collections.sort(styles);
		var languages = this.snippets.languages();

		var radios = new StringBuilder();
		for (var style : styles) {
			radios.append("\t\t\t<label>\n\t\t\t\t<input type=\"radio\" name=\"stylesheet\" value=\"")
					.append(Html.escape(style)).append('"').append("default".equals(style) ? " checked" : "")
					.append(">\n\t\t\t\t").append(Html.escape(style)).append("\n\t\t\t</label>\n");
		}
		var sections = new StringBuilder();
		for (var language : languages) {
			sections.append("<section>\n\t<h3>").append(Html.escape(language)).append("</h3>\n\t<iframe src=\"/detect/")
					.append(Html.escape(language)).append("\" loading=\"lazy\"></iframe>\n</section>\n");
		}

		var head = """
				<style>
					iframe {
						border: 0;
						width: 100%;
					}
					.style-selector {
						display: flex;
						flex-wrap: wrap;
					}
					.style-selector label {
						width: 25%;
					}
				</style>
				""";
		return DemoPages.layout("highlight.java auto-detection", head,
				Html.fill(
						"""
								<h1>highlight.java auto-detection</h1>

								<p>
									This page shows all languages supported by highlight.java, each snippet is highlighted in its own request
									(in an <code>iframe</code>) and its language is detected automatically. Most snippets do not contain working
									code :-).
								</p>
								<p>
									Automatic detection happens in a brute force fashion, each snippet is highlighted in every language: loading
									this page causes {count} × {count} highlights. The requests run in parallel, served by a
									single <code>Highlighter</code>.
								</p>

								<form id="stylesheet-switcher">
									<fieldset>
										<legend>Stylesheet</legend>
										<div class="style-selector">
								{radios}\
										</div>
									</fieldset>
								</form>

								<h2>Automatically detected languages</h2>

								{sections}
								<script>
									const iframes = document.getElementsByTagName('iframe');

									for (const iframe of iframes) {
										iframe.addEventListener('load', function () {
											this.height = this.contentDocument.body.scrollHeight + 'px';
											// pages that load after the stylesheet was switched
											this.contentDocument.getElementById('style').href = document.getElementById('style').href;
										});
									}

									document.getElementById('stylesheet-switcher').addEventListener('change', function () {
										const href = '{cdn}/styles/' + this.stylesheet.value + '.min.css';
										document.getElementById('style').href = href;
										for (const iframe of iframes) {
											if (iframe.contentDocument && iframe.contentDocument.getElementById('style')) {
												iframe.contentDocument.getElementById('style').href = href;
											}
										}
									});
								</script>
								""",
						Map.of("count", String.valueOf(languages.size()), "radios", radios.toString(), "cdn",
								Html.HLJS_CDN, "sections", sections.toString())));
	}

	/**
	 * Auto-detection of a single language, shown in an iframe of the detect page.
	 */
	String detection(String language) {
		var snippet = this.snippet(language);

		var start = System.nanoTime();
		var result = this.highlighter.highlightAuto(snippet);
		var seconds = (System.nanoTime() - start) / 1e9;

		var secondBest = result.getSecondBest();
		var passed = language.equals(result.getLanguage());
		return Html.fill("""
				<!DOCTYPE html>
				<html lang="en">
					<head>
						<meta charset="utf-8">
						<title>{language}</title>
						<link id="style" rel="stylesheet" type="text/css" href="{cdn}/styles/default.min.css">
						<style>
							* { margin: 0; padding: 0; }
							body { font-family: sans-serif; }
						</style>
					</head>
					<body>
						<p>
							Result: {result}
							<small>
								[Expected: {language}; Actual: {actual} ({relevance});
								Second Best: {secondBest} ({secondBestRelevance})]
							</small>
						</p>
						<p>Total Time: {time} secs</p>
						<pre><code class="hljs {actual}">{code}</code></pre>
					</body>
				</html>
				""",
				Map.of("language", Html.escape(language), "result", passed ? "Passed" : "<strong>FAILED</strong>",
						"actual", Html.escape(result.getLanguage()), "relevance", DemoPages.number(result.getRelevance()),
						"secondBest", secondBest == null ? "" : Html.escape(secondBest.getLanguage()),
						"secondBestRelevance", DemoPages.number(secondBest == null ? 0 : secondBest.getRelevance()),
						"time", String.format("%.3f", seconds), "code", result.getValue(), "cdn", Html.HLJS_CDN));
	}

	/** highlight.java next to highlight.js (compare.php). */
	String compare() {
		var rows = new StringBuilder();
		for (var language : this.snippets.languages()) {
			var snippet = this.snippet(language);
			var code = this.highlighter.highlight(language, snippet).getValue();
			rows.append("\t<tr data-lang-comparison>\n").append("\t\t<td class=\"signal\">")
					.append(Html.escape(language)).append("</td>\n")
					.append("\t\t<td class=\"java\"><pre><code class=\"hljs ").append(Html.escape(language))
					.append("\">").append(code).append("</code></pre></td>\n")
					.append("\t\t<td class=\"js\"><pre><code class=\"language-").append(Html.escape(language))
					.append("\">").append(Html.escape(snippet)).append("</code></pre></td>\n").append("\t</tr>\n");
		}

		// highlight.js with the common languages, and the other languages one by one
		var scripts = new StringBuilder(
				Html.fill("<script src=\"{cdn}/highlight.min.js\"></script>\n", Map.of("cdn", Html.HLJS_CDN)));
		for (var language : this.snippets.languages()) {
			scripts.append(Html.fill("<script src=\"{cdn}/languages/{language}.min.js\"></script>\n",
					Map.of("cdn", Html.HLJS_CDN, "language", Html.escape(language))));
		}

		var head = scripts + """
				<style>
					table {
						border-spacing: 0;
						border-collapse: collapse;
						width: 100%;
					}
					th, td {
						border: solid grey 1px;
						max-width: 500px;
						overflow: auto;
						vertical-align: top;
					}
					pre {
						margin: 0;
					}
					pre code {
						display: block;
						padding: 0.5em;
					}
					td.signal {
						padding: 0.5em;
						background-color: #fff900;
					}
				</style>
				""";
		return DemoPages.layout("highlight.java vs highlight.js", head,
				Html.fill(
						"""
								<h1>highlight.java vs highlight.js</h1>

								<p>
									Each snippet highlighted by highlight.java on the server, next to the same snippet highlighted by
									highlight.js {version} in your browser. The language turns green when both are the same, red when they differ.
								</p>
								<p id="summary"></p>

								<table>
									<tr>
										<th>result</th>
										<th>highlight.java</th>
										<th>highlight.js</th>
									</tr>
								{rows}\
								</table>

								<script>
									let same = 0;
									const rows = document.querySelectorAll('tr[data-lang-comparison]');
									for (const row of rows) {
										const js = row.querySelector('td.js code');
										hljs.highlightElement(js);
										const java = row.querySelector('td.java code');
										const equal = java.innerHTML === js.innerHTML;
										row.querySelector('td.signal').style.backgroundColor = equal ? '#ccffcc' : '#ffcccc';
										same += equal ? 1 : 0;
									}
									document.getElementById('summary').textContent =
										same + ' of ' + rows.length + ' snippets are highlighted the same by highlight.java and highlight.js.';
								</script>
								""",
						Map.of("version", Html.escape(Registry.HIGHLIGHT_JS_VERSION), "rows", rows.toString())));
	}

	/** Highlighted code with line numbers (line-numbers.php). */
	String lineNumbers() {
		var code = this.highlighter.highlight("java", this.snippet("java")).getValue();
		var rows = new StringBuilder();
		var n = 0;
		for (var line : HighlightUtilities.splitCodeIntoArray(code)) {
			n++;
			rows.append("\t\t<tr>\n").append("\t\t\t<td id=\"L").append(n).append("\" data-line-number=\"").append(n)
					.append("\"></td>\n").append("\t\t\t<td id=\"LC").append(n)
					.append("\" class=\"blob-code\"><pre><code>").append(line).append("</code></pre></td>\n")
					.append("\t\t</tr>\n");
		}

		var head = """
				<style>
					table {
						border-collapse: collapse;
						border-spacing: 0;
						width: 100%;
					}
					th, td {
						border: none;
						overflow: auto;
					}
					td[data-line-number] {
						border-right: 1px solid grey;
						padding: 0 15px;
						text-align: right;
						width: 1%;
					}
					td[data-line-number]::before {
						color: rgba(0, 0, 0, 0.5);
						content: attr(data-line-number);
						display: block;
					}
					.blob-code {
						padding: 0 15px;
					}
					.blob-code pre {
						margin: 0;
					}
				</style>
				""";
		return DemoPages.layout("highlight.java with line numbers", head,
				Html.fill(
						"""
								<h1>Render highlight.java with line numbers</h1>

								<p>
									Here's a demo of rendering the result of highlight.java with line numbers, with the
									<code>HighlightUtilities.splitCodeIntoArray()</code> function: each line is valid HTML on its own, also when
									a span (like a multi-line comment) continues on the next line.
								</p>

								<table class="hljs">
									<tbody>
								{rows}\
									</tbody>
								</table>
								""",
						Map.of("rows", rows.toString())));
	}

	/**
	 * The simplest use of highlight.java: this page shows its own template
	 * (example.php), with {language} and {code} filled in.
	 */
	String example() {
		var template = new String(DemoServer.resource(DemoPages.class, "example.html"), StandardCharsets.UTF_8);
		var result = this.highlighter.highlight("html", template);
		// fill does not look into the values, so the {code} in the highlighted code
		// stays
		return DemoPages.layout("highlight.java example", "",
				Html.fill(template, Map.of("language", Html.escape(result.getLanguage()), "code", result.getValue())));
	}

	/** The raw snippet of a language. */
	String snippet(String language) {
		return this.snippets.snippet(language)
				.orElseThrow(() -> new NotFoundException("Unknown language: " + language));
	}

	/** The page around the content (the base template). */
	private static String layout(String title, String head, String body) {
		return Html.fill("""
				<!DOCTYPE html>
				<html lang="en">
					<head>
						<meta charset="utf-8">
						<title>{title}</title>
						<link id="style" rel="stylesheet" type="text/css" href="{cdn}/styles/default.min.css">
						<style>
							body {
								font-family: sans-serif;
								margin: 2rem;
							}
							p {
								max-width: 50rem;
							}
							nav a {
								margin-right: 1rem;
							}
						</style>
				{head}\
					</head>
					<body>
						<nav>
							<a href="/">highlight.java demo</a>
							<a href="/detect">Auto-detection</a>
							<a href="/compare">Comparison with highlight.js</a>
							<a href="/line-numbers">Line numbers</a>
							<a href="/example">Example</a>
						</nav>
				{body}\
					</body>
				</html>
				""", Map.of("title", Html.escape(title), "head", head, "body", body, "cdn", Html.HLJS_CDN));
	}

	/** A number like JavaScript shows it: 12 rather than 12.0, 10.01 as it is. */
	private static String number(double value) {
		return value == Math.rint(value) && !Double.isInfinite(value) ? String.valueOf((long) value) : String.valueOf(value);
	}
}
