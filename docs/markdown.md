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
var route =
    SiteRoute.of("/guide", title, DocLayout.of(page.body()))
        .withDescription(page.frontMatter().value("description").orElseThrow());
```

`parse` returns a `MarkdownPage` with the front matter and the body as `Content`. Place the body in `DocLayout`, in `Prose.of(page.body())`, or in any other parent on a static page. `DocLayout` sizes headings and spaces paragraphs, lists, quotes and rules as `Prose` does.

`parse(Path)` reads UTF-8 and uses the supplied path in diagnostics. For synchronized content, `parse("otlp4j/public-api.md", text)` gives an in-memory source a stable name. `parse(text)` uses `<markdown>`. Source names stay out of the generated HTML. See [Markdown diagnostics](diagnostics.md#trace-markdown-diagnostics).

For an imported collection, use `Markdown.of().withOrigin(archive)` to associate a host-defined source with the parsed elements. The compiler can then [warn on skipped heading levels in that collection](diagnostics.md#warn-on-imported-content) while requiring a complete outline elsewhere.

## Write Markdown inside Java

Use `md` for a few sentences with emphasis, code or links:

```java
import static dev.nthings.tessera.markdown.Markdown.md;

var intro = section(
    h2("Predictable"),
    md("Redux helps you write applications that **behave consistently** and are *easy to test*."));
```

`md` returns the same blocks as a page body, so a sentence becomes a `<p>`. Place it in a parent such as `section`, `div` or `li`. In a `p` it reports [`invalid-nesting`](rules.md#invalid-nesting). A diagnostic names the text by its first words, as in `md("Redux helps you write applications that ...")`.

## Read front matter

Front matter is YAML between `---` lines at the top of the file.

| Call | Returns |
| --- | --- |
| `frontMatter().value("title")` | The first value of a key, or empty when the key is missing or has no value |
| `frontMatter().list("tags")` | Every value of a key, such as a YAML list |
| `frontMatter().values()` | Every key with a scalar or flat list value, with its values as strings |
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
| Images, with an optional size in pixels, `{width=640 height=480}` | `Image` with dimensions, or `unknownDimensions()` unless both are given. Without alternative text, as in `![](wave.png)`, the image is decorative and gets `role="presentation"` |
| Bullet and ordered lists, task lists `- [x]` | Lists; tight items drop their `<p>`; a task starts with a disabled, labelled checkbox |
| Tables with `:---:` alignment | Native `<table>` with aligned cells in a keyboard-focusable scrolling box. Named headings use `th scope="col"`. Empty header cells use `td` to preserve alignment |
| Fenced and indented code | `CodeBlock` with the fence's language, syntax-colored when `CodeBlock` knows it |
| `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]`, `[!CAUTION]` | `Callout`; text after the marker becomes the title; alerts may nest |
| `[^label]` footnotes and inline `^[notes]` | `Footnote` references and the page's footnotes list; notes may hold blocks and refer to other notes |
| Raw HTML blocks and inline tags | `Documents.rawHtml`, without escaping |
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

Raw HTML bypasses escaping, so parse only Markdown you trust. It works in any block, including headings and footnotes. The title of an alert keeps only its text.

The compiler checks the links in raw HTML and accepts its ids as targets, so `[Jump](#here)` can lead to `<a id="here"></a>`. It does not check the rest, such as alternative text or nesting. `withUrlResolver` does not rewrite the links in raw HTML.

## Place several texts on a page

Two texts with a `## Setup` heading would give one page two `setup` ids, which reports `duplicate-id`. Give each text a prefix:

```java
var java = Markdown.of().withHeadingIdPrefix("java-").parse(javaGuide).body();
var kotlin = Markdown.of().withHeadingIdPrefix("kotlin-").parse(kotlinGuide).body();
```

The headings become `java-setup` and `kotlin-setup`, and a link to `#setup` inside each text leads to its own heading. Links from elsewhere use the full id.

## Render fences with components

`withFence(language, renderer)` replaces the `CodeBlock` for one fence language. The renderer receives a `Fence` with the language, the whole info string, the code, and the line on which the code starts:

```java
var markdown =
    Markdown.of()
        .withFence("mermaid", fence -> custom("mermaid-diagram").text(fence.code()));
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
static MarkdownPage parse(Path root, Path file) throws IOException {
  var source = URI.create("/" + root.relativize(file));
  return Markdown.of()
      .withUrlResolver(url -> {
        var target = source.resolve(url);
        return target.isAbsolute() ? url : target.toString().replaceFirst("\\.md(?=#|$)", "/");
      })
      .parse(file);
}
```

The resolver receives the URL as written, so this method resolves it against the file that holds it. In `docs/guide.md`, `setup.md#install` becomes `/docs/setup/#install`. Links to other sites stay as they are.

## Typography and added texts

These options adjust how prose renders:

```java
var markdown = Markdown.of().withHeadingPermalinks().withSmartPunctuation();
```

- `withHeadingPermalinks()` calls `Heading.permalink()` on every heading from level 2 down, so each one ends with a link to its own anchor.
- `withSmartPunctuation()` turns straight quotes into curly ones, `--` into an en dash, `---` into an em dash, and `...` into an ellipsis. Code spans, code blocks, bare URLs, and raw code elements such as `<kbd>` keep the source text. Heading ids come from the source text, so `## Don't panic` keeps the id `dont-panic`.

Three more options put the texts that the module adds in the language of the page:

```java
var markdown =
    Markdown.of()
        .withHeadingPermalinks(title -> "Link para " + title)
        .withTaskLabels("Feito", "A fazer")
        .withAlertTitles(kind -> titles.get(kind));
```

Alerts with a title of their own keep it. To name the footnote links, place a [`Footnotes` list](documents.md#place-footnotes) on the page.
