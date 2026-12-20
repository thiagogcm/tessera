# Markdown

`tessera-markdown` turns Markdown pages into document content. It parses CommonMark with the GitHub Flavored Markdown extensions through [commonmark-java](https://github.com/commonmark/commonmark-java), then builds Tessera elements from the syntax tree. Headings join the page outline, links are checked by site link validation, and code, alerts, and footnotes use the matching Tessera components.

```xml
<dependency>
    <groupId>dev.nthings</groupId>
    <artifactId>tessera-markdown</artifactId>
    <version>${tessera.version}</version>
</dependency>
```

On the module path, require `dev.nthings.tessera.markdown`. It requires `dev.nthings.tessera.compiler` transitively.

## Parse a page

```java
var markdown = Markdown.of();
var page = markdown.parse(Files.readString(Path.of("content/guide.md")));

var title = page.frontMatter().value("title").orElseThrow();
var document =
    PageDocument.of(title, DocLayout.of(page.body()))
        .withDescription(page.frontMatter().value("description").orElseThrow());
var route = SiteRoute.of("/guide", document);
```

`parse` never fails. It returns a `MarkdownPage` with the front matter and the body as `DocumentContent`. The body holds document content, so place it in a document container such as `DocLayout`, a `DocumentElement`, or the page body itself. Portable containers such as `Prose` do not accept it.

## Read front matter

Front matter is YAML between `---` lines at the top of the file.

| Call | Returns |
| --- | --- |
| `frontMatter().value("title")` | The first value of a key, or empty |
| `frontMatter().list("tags")` | Every value of a key, such as a YAML list |
| `frontMatter().values()` | All keys with their values as strings |
| `frontMatter().yaml()` | The raw YAML, for a YAML library when you need nested maps or typed values |

A page without front matter returns `FrontMatter.NONE`.

## Supported syntax

| Markdown | Output |
| --- | --- |
| Headings | `Heading` with a GitHub-style id (`setup-mvn`, then `setup-mvn-1`), added to the page outline |
| Paragraphs, emphasis, strong, inline code, line breaks | Native elements |
| `~~strikethrough~~` | `<del>` |
| Links, autolinks (`https://`, `www.`, email) | `<a href>`, checked by site link validation |
| Images, with optional `{width=640 height=480}` | `Image` with dimensions, or `unknownDimensions()` without them |
| Bullet and ordered lists, task lists `- [x]` | Lists; tight items drop their `<p>`; tasks are disabled, labelled checkboxes |
| Tables with `:---:` alignment | Native `<table>` with `th scope="col"` and aligned cells |
| Fenced and indented code | `CodeBlock` with the fence's language, syntax-colored when `CodeBlock` knows it |
| `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]`, `[!CAUTION]` | `Callout`; text after the marker becomes the title; alerts may nest |
| `[^label]` footnotes and inline `^[notes]` | `Footnote` references and the page's footnotes list |
| Raw HTML blocks and inline tags | Emitted as written with `Documents.rawHtml` |
| Blockquotes, thematic breaks | `<blockquote>`, `<hr>` |

## Use raw HTML

Raw HTML passes through unchanged, which suits tables with merged cells or custom classes:

```markdown
<table class="matrix">
  <tr><th colspan="2">Engine</th></tr>
  <tr><td>Chromium</td><td>Firefox</td></tr>
</table>

Press <kbd>Ctrl</kbd>+<kbd>K</kbd> to search.
```

Raw HTML bypasses escaping and validation, so parse only Markdown you trust. Headings, alerts, and footnotes hold portable content: raw HTML, a footnote reference, or fence-renderer output inside one reports `markdown-unplaceable-content` with its line number when the page compiles.

## Render fences with components

`withFence(language, renderer)` replaces the `CodeBlock` for one fence language. The renderer receives a `Fence` with the language, the whole info string, and the code:

```java
var markdown =
    Markdown.of()
        .withFence("mermaid", fence -> Elements.custom("mermaid-diagram").text(fence.code()));
```

Languages match case-insensitively on the first word of the info string. Register the element's script with a document component as described in [Documents](documents.md#contribute-a-page-script).

### Highlight code during parsing

`withHighlighter` takes a [CodeHighlighter](../tessera-markdown/src/main/java/dev/nthings/tessera/markdown/CodeHighlighter.java). It receives the source and lowercase language and returns a complete portable element. A dedicated `withFence` renderer takes precedence. Return `Optional.empty()` to keep the built-in `CodeBlock`. Untagged fences and indented code always use `CodeBlock`.

```java
var markdown = Markdown.of().withHighlighter((source, language) ->
    language.equals("log")
        ? Optional.of(pre().child(code().text(source).textColor(Tokens.TEXT_MUTED)))
        : Optional.empty());
```

### Example: Shiki on GraalJS

The [example application](../examples/graaljs/src/main/java/example/Demo.java) loads a [JavaScript bundle](../examples/graaljs/shiki.mjs) with GraalJS and uses [TokensView](../examples/graaljs/src/main/java/example/TokensView.java) to copy token text and colors into Tessera elements. Parse all pages before closing the context. The resulting pages can be compiled afterward.

```java
var highlight = js.getBindings("js").getMember("Shiki").getMember("highlight");
var markdown = Markdown.of().withHighlighter((code, language) ->
    TokensView.render(language, highlight.execute(code, language)));
```

Use Oracle GraalVM 25.6.5.1 (`sdk env` with SDKMAN), Node.js 20+ and npm. Run `just shiki` for Java, JSON, Bash and XML samples or `just shiki path/to/page.md` for a trusted local file. The `examples` profile keeps GraalJS out of the default build. The recipe writes `examples/graaljs/target/demo.html`.

Run `just shiki-native path/to/page.md` with the [Native Image prerequisites](https://www.graalvm.org/latest/reference-manual/native-image/) to compare native and JVM output byte for byte. Keep the example dependencies off the [Web Image](browser-rendering.md) classpath.

Shiki runs during parsing. Tessera renders escaped text and GitHub light and dark token colors without shipping Shiki to the browser. The prototype ignores font styles and disables the per-line tokenization timeout so cold grammar compilation can finish. The demo times two parses and checks that both produce identical HTML.

## Rewrite links

Markdown often links to other `.md` files. `withUrlResolver` rewrites every link and image URL before it is placed, so site link validation checks the final URL:

```java
var markdown =
    Markdown.of()
        .withUrlResolver(url -> url.replaceFirst("\\.md(#|$)", "/$1"));
```

## Typography

Two options adjust how prose renders:

```java
var markdown = Markdown.of().withHeadingPermalinks().withSmartPunctuation();
```

- `withHeadingPermalinks()` calls `Heading.permalink()` on every heading from level 2 down, so each one ends with a link to its own anchor.
- `withSmartPunctuation()` turns straight quotes into curly ones, `--` into an en dash, `---` into an em dash, and `...` into an ellipsis. Code spans, code blocks, and raw HTML keep the source text. Heading ids come from the source text, so `## Don't panic` keeps the id `dont-panic`.
