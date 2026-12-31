package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("CodeBlock")
class CodeBlockTest {
  static Stream<Arguments> sources() {
    return Stream.of(
        argumentSet("empty input", CodeBlock.of(""), List.of("")),
        argumentSet("no rows", CodeBlock.ofLines(), List.of()),
        argumentSet("LF", CodeBlock.of("a\nb"), List.of("a", "b")),
        argumentSet("CRLF and lone CR", CodeBlock.of("a\r\nb\rc"), List.of("a", "b", "c")),
        argumentSet("trailing newline", CodeBlock.of("a\n"), List.of("a", "")),
        argumentSet("blank line", CodeBlock.of("a\n\nb"), List.of("a", "", "b")),
        argumentSet("embedded newline", CodeBlock.ofLines("a\nb", "c"), List.of("a\nb", "c")));
  }

  @Test
  void annotationsFollowNumberedRowsInSourceOrder() {
    var block =
        CodeBlock.ofLines("a\r\nb", "", "cd")
            .annotate(6, 7, span())
            .annotate(0, 3, span())
            .annotate(5, 6, span());
    assertThatIllegalArgumentException().isThrownBy(() -> block.annotate(4, 5, span()));
    assertThat(renderMain(block).element("pre > code").select(".code-line > span"))
        .extracting(Element::text)
        .containsExactly("a\nb", "c", "d");
  }

  @ParameterizedTest
  @MethodSource("sources")
  @DisplayName("renders one line per source line")
  void splitsSourceIntoLines(CodeBlock block, List<String> lines) {
    var code = renderMain(block).element("pre > code");

    assertThat(code.children()).extracting(Element::text).containsExactlyElementsOf(lines);
  }

  @Test
  @DisplayName("scrollable code is keyboard focusable")
  void codeIsKeyboardFocusable() {
    assertThat(renderMain(CodeBlock.of("x")).element("pre")).hasAttribute("tabindex", "0");
  }

  @Test
  @DisplayName("the header shows the filename and the language above the code")
  void headerShowsFilenameAndLanguage() {
    var page =
        renderMain(
            CodeBlock.ofLines("const greeting = 'hello';")
                .filename("index.js")
                .language("javascript"));

    assertThat(page.element("main > *").text())
        .containsSubsequence("index.js", "javascript", "const greeting = 'hello';");
  }

  @Test
  @DisplayName("a plain block keeps its filename and colors, and drops the language label")
  void plainBlockDropsLanguage() {
    var page = renderMain(CodeBlock.of("int a = 1;").filename("A.java").language("java").plain());

    assertThat(page.element(".code-header").text()).isEqualTo("A.java");
    assertThat(page.elements("pre [class^=tok-]")).isNotEmpty();
    assertThat(renderMain(CodeBlock.of("a").language("java").plain()).elements(".code-header"))
        .isEmpty();
  }

  @Test
  @DisplayName("source markup is shown as text, never parsed")
  void escapesSourceMarkup() {
    var page = renderMain(CodeBlock.ofLines("<script>alert('x')</script>", "a & b"));

    assertThat(page.element("pre").select("script")).isEmpty();
    assertThat(page.element("pre > code").children())
        .extracting(Element::text)
        .containsExactly("<script>alert('x')</script>", "a & b");
  }

  /// `source` in `language`, each colored span as `kind:text`.
  private static List<String> tokens(String language, String source) {
    return renderMain(CodeBlock.of(source).language(language))
        .elements("pre [class^=tok-]")
        .stream()
        .map(span -> span.className().substring(4) + ":" + span.text())
        .toList();
  }

  static Stream<Arguments> highlighted() {
    return Stream.of(
        argumentSet(
            "Java",
            "java",
            "@Override\npublic String name() { return \"x\" + 1; } // done",
            List.of(
                "meta:@Override",
                "keyword:public",
                "type:String",
                "function:name",
                "keyword:return",
                "string:\"x\"",
                "constant:1",
                "comment:// done")),
        argumentSet(
            "TypeScript",
            "ts",
            "const n: number = `a${b}`; // c",
            List.of("keyword:const", "keyword:number", "string:`a${b}`", "comment:// c")),
        argumentSet(
            "JSON",
            "json",
            "{\"a\": [1, true, \"b\"]}",
            List.of("property:\"a\"", "constant:1", "constant:true", "string:\"b\"")),
        argumentSet(
            "CSS",
            "css",
            "a:hover { color: rgb(0 0 0); margin: 2px !important; }",
            List.of(
                "property:color",
                "function:rgb",
                "constant:0",
                "constant:0",
                "constant:0",
                "property:margin",
                "constant:2px",
                "keyword:!important")),
        argumentSet(
            "HTML",
            "html",
            "<!doctype html><a href=\"/x\" hidden>Go &amp; see</a><!-- c -->",
            List.of(
                "meta:<!doctype html>",
                "tag:<a",
                "property:href",
                "string:\"/x\"",
                "property:hidden",
                "tag:>",
                "constant:&amp;",
                "tag:</a",
                "tag:>",
                "comment:<!-- c -->")),
        argumentSet(
            "shell",
            "bash",
            "if [ -n \"$HOME\" ]; then echo $USER # hi\nfi",
            List.of(
                "keyword:if",
                "string:\"$HOME\"",
                "keyword:then",
                "constant:$USER",
                "comment:# hi",
                "keyword:fi")),
        argumentSet(
            "YAML",
            "yaml",
            "---\ntitle: \"Hi\"\ntags:\n  - a\ndraft: false # no\ncount: 3",
            List.of(
                "meta:---",
                "property:title",
                "string:\"Hi\"",
                "property:tags",
                "property:draft",
                "constant:false",
                "comment:# no",
                "property:count",
                "constant:3")),
        argumentSet(
            "Python",
            "py",
            "@cache\ndef f(x):\n    return None  # n",
            List.of(
                "meta:@cache",
                "keyword:def",
                "function:f",
                "keyword:return",
                "constant:None",
                "comment:# n")),
        argumentSet(
            "SQL",
            "sql",
            "SELECT count(*) FROM t WHERE name = 'o''k'; -- c",
            List.of(
                "keyword:SELECT",
                "function:count",
                "keyword:FROM",
                "keyword:WHERE",
                "string:'o''k'",
                "comment:-- c")));
  }

  @ParameterizedTest
  @MethodSource("highlighted")
  @DisplayName("a known language colors the source's syntax")
  void highlightsSyntax(String language, String source, List<String> expected) {
    assertThat(tokens(language, source)).containsExactlyElementsOf(expected);
  }

  static Stream<Arguments> longLiterals() {
    var text = "x".repeat(50_000);
    return Stream.of(
        argumentSet("double-quoted", "java", '"' + text + '"', "string"),
        argumentSet("single-quoted", "js", "'" + text + "'", "string"),
        argumentSet("template", "ts", "`" + text + "`", "string"),
        argumentSet("shell", "sh", '"' + text + '"', "string"),
        argumentSet("YAML", "yaml", "- '" + text + "'", "string"),
        argumentSet("SQL", "sql", "'" + text + "'", "string"),
        argumentSet("markup attribute", "html", "<a " + text + ">", "property"));
  }

  @ParameterizedTest
  @MethodSource("longLiterals")
  @DisplayName("a very long literal is colored as one span")
  void highlightsLongLiterals(String language, String source, String kind) {
    assertThat(tokens(language, source))
        .filteredOn(token -> token.length() > 50_000)
        .singleElement()
        .satisfies(token -> assertThat(token).startsWith(kind + ":"));
  }

  @Test
  @DisplayName("a block comment that spans lines is colored on each line, and the text is kept")
  void spansCrossLines() {
    var code =
        renderMain(CodeBlock.of("/* a\n\n b */ int x;").language("Java")).element("pre > code");

    assertThat(code.children())
        .extracting(Element::wholeText)
        .containsExactly("/* a", "", " b */ int x;");
    assertThat(code.select(".tok-comment"))
        .extracting(Element::wholeText)
        .containsExactly("/* a", " b */");
    assertThat(code.select(".tok-keyword")).extracting(Element::text).containsExactly("int");
  }

  @RepeatedTest(400)
  @DisplayName("colors and annotations never change the source, however broken it is")
  void keepsAnySource(RepetitionInfo run) {
    var random = new Random(run.getCurrentRepetition());
    var languages = List.of("java", "ts", "json", "css", "html", "bash", "yaml", "py", "sql", "?");
    var parts =
        List.of(
            "\"", "'", "`", "${", "}", "/*", "*/", "//", "#", "--", "<!--", "-->", "<a", ">", "</",
            "&amp;", "&", "\\", "\"\"\"", "|\n", "- ", "k: ", "@x", "f(", ")", "0x1F", "1.5e",
            "return ", "a", "é", "😀", "\t", "  ", "\n", "\n", "\n\n");
    var source =
        random
            .ints(1 + random.nextInt(25), 0, parts.size())
            .mapToObj(parts::get)
            .collect(Collectors.joining());
    var lines = source.split("\n", -1);
    var block = CodeBlock.of(source).language(languages.get(random.nextInt(languages.size())));
    var notes = new ArrayList<String>();
    var lineStart = 0;
    for (var line : lines) {
      if (!line.isEmpty()) {
        var characters = line.codePointCount(0, line.length());
        var from = random.nextInt(characters);
        var start = line.offsetByCodePoints(0, from);
        var end = line.offsetByCodePoints(start, 1 + random.nextInt(characters - from));
        block = block.annotate(lineStart + start, lineStart + end, span().attr("title", "Note"));
        notes.add(line.substring(start, end));
      }
      lineStart += line.length() + 1;
    }

    var code = renderMain(block).element("pre > code");

    assertThat(code.children()).extracting(Element::wholeText).containsExactly(lines);
    assertThat(code.select("[title]"))
        .extracting(Element::wholeText)
        .containsExactlyElementsOf(notes);
  }

  @Test
  @DisplayName("an unknown language or no language leaves the source plain")
  void unknownLanguageStaysPlain() {
    assertThat(tokens("brainfuck", "+[>+<-]")).isEmpty();
    assertThat(renderMain(CodeBlock.of("int x;")).elements("pre [class^=tok-]")).isEmpty();
  }

  @Test
  @DisplayName("an annotation holds its part of the code, with the syntax colors and the text kept")
  void annotatesParts() {
    var source = "var a = Duration.ofSeconds(5);\n\nrun(a);";
    var link = a("/duration/").attr("title", "A time");
    var block =
        CodeBlock.of(source)
            .language("java")
            .annotate(at(source, "run"), at(source, "run") + 3, span().attr("title", "Runs it"))
            .annotate(at(source, "Duration"), at(source, ".of"), link);

    var code = renderMain(block, block).elements("pre > code").getLast();

    assertThat(code.children())
        .extracting(Element::wholeText)
        .containsExactly("var a = Duration.ofSeconds(5);", "", "run(a);");
    assertThat(code.select("a[href=/duration/] > .tok-type").text()).isEqualTo("Duration");
    assertThat(code.select("[title]")).extracting(Element::text).containsExactly("Duration", "run");
  }

  @Test
  @DisplayName("an annotation can end inside a token or hold several")
  void annotatesAcrossTokens() {
    var block =
        CodeBlock.of("f(\"a-b\", 1)")
            .language("java")
            .annotate(3, 4, a("/a/"))
            .annotate(5, 10, a("/b/"));

    var line = renderMain(block).element(".code-line");

    assertThat(line.wholeText()).isEqualTo("f(\"a-b\", 1)");
    assertThat(line.select("a")).extracting(Element::wholeText).containsExactly("a", "b\", 1");
    assertThat(line.select("a[href=/b/] > [class^=tok-]"))
        .extracting(Element::className)
        .containsExactly("tok-string", "tok-constant");
  }

  @Test
  @DisplayName("an annotation is one part of one line, apart from the others")
  void rejectsMisplacedAnnotations() {
    var block = CodeBlock.of("one two\nthree").annotate(4, 7, a("/two/"));

    for (var range : List.of(List.of(3, 5), List.of(6, 7), List.of(0, 5), List.of(4, 7))) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> block.annotate(range.get(0), range.get(1), span()))
          .withMessageContaining("overlaps the one at 4");
    }
    for (var range : List.of(List.of(-1, 2), List.of(2, 2), List.of(7, 9), List.of(8, 14))) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> block.annotate(range.get(0), range.get(1), span()))
          .withMessageContaining("not a part of one line");
    }
    assertThat(renderMain(block.annotate(0, 4, span()).annotate(8, 13, span())).elements("a"))
        .hasSize(1);
  }

  private static int at(String source, String part) {
    return source.indexOf(part);
  }
}
