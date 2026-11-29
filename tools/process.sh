#!/bin/bash
# Updates highlight.java to a version of highlight.js: transpiles the language
# definitions, copies the stylesheets and the tests, and verifies the result.
#
# usage: tools/process.sh [highlight.js version]
#
# Requires curl, node, a JDK (17+) and Maven.
set -e

HLJS_V="${1:-11.11.2}"
HLJS_DL="https://api.github.com/repos/highlightjs/highlight.js/tarball/$HLJS_V"

cd "$(dirname "$0")"
ROOT="$(cd .. && pwd)"
TEST_RESOURCES="$ROOT/src/test/resources/org/scrivo/highlight"

curl -L "$HLJS_DL" --output "lib_highlight.tar.gz"

rm -rf lib_highlight
mkdir lib_highlight
tar xzf lib_highlight.tar.gz -C lib_highlight --strip-components 1

# Transpile the language definitions into Java classes and verify them
(cd transpiler && npm install --silent)
rm -f "$ROOT"/src/main/java/org/scrivo/highlight/languages/*.java "$ROOT"/src/main/java/org/scrivo/highlight/languages/lib/*.java
node transpiler/generate.js lib_highlight
(cd "$ROOT" && mvn -q compile)
bash transpiler/verify.sh lib_highlight

# Copy the stylesheets, with an index of the themes and their background colors
node styles.js lib_highlight

# Copy the unit tests
rm -rf "$TEST_RESOURCES/detect" "$TEST_RESOURCES/markup"
cp -a lib_highlight/test/detect "$TEST_RESOURCES/detect"
cp -a lib_highlight/test/markup "$TEST_RESOURCES/markup"
rm -f "$TEST_RESOURCES"/{detect,markup}/index.js

# The sample snippet of each language for the demo
DEMO_SNIPPETS="$ROOT/src/main/resources/org/scrivo/highlight/demo/snippets"
rm -rf "$DEMO_SNIPPETS"
mkdir -p "$DEMO_SNIPPETS"
for f in "$TEST_RESOURCES"/detect/*/default.txt; do
	cp "$f" "$DEMO_SNIPPETS/$(basename "$(dirname "$f")").txt"
done

# Build highlight.js, to generate the expected results of new tests with (the
# dev dependencies of some releases conflict, like eslint in 11.5.0)
(cd lib_highlight && npm install --legacy-peer-deps && node tools/build.js -t browser)

# What highlight.js detects for each auto-detection sample, for DetectionTest
node detect.js lib_highlight/build/highlight.js "$TEST_RESOURCES/detect" > "$TEST_RESOURCES/detect.expect.txt"

(cd "$ROOT" && mvn -q clean install)
