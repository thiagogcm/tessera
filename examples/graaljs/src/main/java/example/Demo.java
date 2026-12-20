package example;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.document.components.DocLayout;
import dev.nthings.tessera.markdown.Markdown;
import dev.nthings.tessera.markdown.MarkdownPage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.SandboxPolicy;

final class Demo {
  private Demo() {}

  public static void main(String[] args) throws IOException {
    var source = System.getProperty("shiki.source", "");
    var markdown =
        source.isBlank()
            ? """
            # Shiki on GraalJS

            ~~~java
            record Greeting(String name) {
              String html() {
                return "<strong>" + name + "</strong>";
              }
            }
            ~~~

            ~~~json
            {"enabled": true, "version": 25}
            ~~~

            ~~~bash
            echo "Hello $USER"
            ~~~

            ~~~xml
            <project name="Tessera"/>
            ~~~
            """
            : Files.readString(Path.of(source));
    MarkdownPage first;
    MarkdownPage second;
    long ready;
    long parsed;
    long repeated;
    var start = System.nanoTime();
    var sink = OutputStream.nullOutputStream();
    try (var js =
            Context.newBuilder("js")
                .sandbox(SandboxPolicy.CONSTRAINED)
                .out(sink)
                .err(sink)
                .build();
        var input = Objects.requireNonNull(Demo.class.getResourceAsStream("/shiki.js"))) {
      js.eval("js", new String(input.readAllBytes(), StandardCharsets.UTF_8));
      var highlight = js.getBindings("js").getMember("Shiki").getMember("highlight");
      var parser =
          Markdown.of()
              .withHighlighter((code, language) ->
                  TokensView.render(language, highlight.execute(code, language)));
      ready = System.nanoTime();
      first = parser.parse(markdown);
      parsed = System.nanoTime();
      second = parser.parse(markdown);
      repeated = System.nanoTime();
    }
    var html = compile(first);
    if (!html.equals(compile(second))) {
      throw new IllegalStateException("Cold and warm renders differ");
    }
    var output = Path.of("examples/graaljs/target/demo.html");
    Files.writeString(output, html);
    System.out.printf(
        "Shiki init %.0f ms, Markdown + highlighting %.0f ms, repeat %.0f ms, %d bytes at %s%n",
        (ready - start) / 1e6,
        (parsed - ready) / 1e6,
        (repeated - parsed) / 1e6,
        Files.size(output),
        output);
  }

  private static String compile(MarkdownPage page) {
    return Compiler.forPage().compile(PageDocument.of("Shiki", DocLayout.of(page.body()))).html();
  }
}
