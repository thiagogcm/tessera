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
var page = markdown.parse(Path.of("content/guide.md"));

var title = page.frontMatter().value("title").orElseThrow();
var document =
    PageDocument.of(title, DocLayout.of(page.body()))
        .withDescription(page.frontMatter().value("description").orElseThrow());
var route = SiteRoute.of("/guide", document);
```

`parse` returns a `MarkdownPage` with the front matter and the body as `DocumentContent`. The body holds document content, so place it in a document container such as `DocLayout`, a `DocumentElement`, or the page body itself. Portable containers such as `Prose` do not accept it.

`parse(Path)` reads UTF-8 and uses the supplied path in diagnostics. For synchronized content, `parse("otlp4j/public-api.md", text)` gives an in-memory source a stable name. `parse(text)` uses `<markdown>`. Source names stay out of the generated HTML. See [Markdown diagnostics](diagnostics.md#trace-markdown-diagnostics).

For an imported collection, use `Markdown.of().withOrigin(archive)` to associate a host-defined source with the parsed elements. The compiler can then [warn on skipped heading levels in that collection](diagnostics.md#warn-on-imported-content) while requiring a complete outline elsewhere.

## Read front matter

Front matter is YAML between `---` lines at the top of the file.

| Call | Returns |
| --- | --- |
| `frontMatter().value("title")` | The first value of a key, or empty when the key is missing or has no value |
| `frontMatter().list("tags")` | Every value of a key, such as a YAML list |
| `frontMatter().values()` | All keys with their values as strings |
| `frontMatter().yaml()` | The raw YAML, for a YAML library when you need nested maps or typed values |

A page without front matter returns `FrontMatter.NONE`. The parser reads block lists and inline lists such as `tags: ["Java, JVM", web]`. Dates, booleans and numbers stay strings. Use `frontMatter().yaml()` for nested structures. Invalid YAML, duplicate keys, non-mapping roots and a missing closing `---` throw `MarkdownParseException`, an `IllegalArgumentException` with the position in the file. Write a thematic break at the very start of a page as `***`, because `---` opens front matter there. You can also read a standalone YAML mapping with `FrontMatter.parse(yaml)`.

Pass the tags to site search with `route.withSearch(route.search().withKeywords(page.frontMatter().list("tags")))`.

## Supported syntax

| Markdown | Output |
| --- | --- |
| Headings | `Heading` with a GitHub-style id (`setup-mvn`, then `setup-mvn-1`), added to the page outline |
| Paragraphs, emphasis, strong, inline code, line breaks | Native elements |
| `~~strikethrough~~` | `<del>` |
| Links, autolinks (`https://`, `www.`, email) | `<a href>`, checked by site link validation |
| Images, with optional `{width=640 height=480}` | `Image` with dimensions, or `unknownDimensions()` without them |
| Bullet and ordered lists, task lists `- [x]` | Lists; tight items drop their `<p>`; tasks are disabled, labelled checkboxes |
| Tables with `:---:` alignment | Native `<table>` with aligned cells in a keyboard-focusable scrolling box. Named headings use `th scope="col"`. Empty header cells use `td` to preserve alignment |
| Fenced and indented code | `CodeBlock` with the fence's language, syntax-colored when `CodeBlock` knows it |
| `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]`, `[!CAUTION]` | `Callout`; text after the marker becomes the title; alerts may nest |
| `[^label]` footnotes and inline `^[notes]` | `Footnote` references and the page's footnotes list; notes may hold blocks and refer to other notes |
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

Raw HTML bypasses escaping and validation, so parse only Markdown you trust. It works anywhere, including inside headings, alerts, and footnotes.

## Render fences with components

`withFence(language, renderer)` replaces the `CodeBlock` for one fence language. The renderer receives a `Fence` with the language, the whole info string, the code, and the line on which the code starts:

```java
var markdown =
    Markdown.of()
        .withFence("mermaid", fence -> Elements.custom("mermaid-diagram").text(fence.code()));
```

Languages match case-insensitively on the first word of the info string. Register the element's script with a document component as described in [Documents](documents.md#contribute-a-page-script).

`withCode(renderer)` replaces the `CodeBlock` for every other code block, such as to leave out line numbers or to add a copy button. An indented block has an empty language:

```java
var plain =
    Markdown.of()
        .withCode(code -> CodeBlock.of(code.code()).language(code.language()).plain());
```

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
- `withSmartPunctuation()` turns straight quotes into curly ones, `--` into an en dash, `---` into an em dash, and `...` into an ellipsis. Code spans, code blocks, bare URLs, and raw code elements such as `<kbd>` keep the source text. Heading ids come from the source text, so `## Don't panic` keeps the id `dont-panic`.
