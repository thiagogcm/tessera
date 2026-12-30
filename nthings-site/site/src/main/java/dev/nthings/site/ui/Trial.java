package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.BenchFrame;
import dev.nthings.site.lab.adf.AdfBench;
import dev.nthings.site.lab.otlp.OtlpBench;
import dev.nthings.site.lab.search.SearchBench;
import dev.nthings.site.lab.search.SearchIndex;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import java.util.function.UnaryOperator;

/// A library at work on a bench. The page carries the bench as markup, and the visitor decides
/// whether to download the library that brings it to life.
///
/// @param host the id of the element that holds the bench
/// @param view the view of the image that takes it over
/// @param library what the button that starts it names
/// @param still the bench as markup, around that button
public record Trial(
    String host, String view, String library, Lab lab, UnaryOperator<IntoElement> still)
    implements DocumentScope {

  /// Published bytes of the image, launcher and any index, before HTTP compression.
  public record Lab(WasmBundle bundle, long bytes) {}

  /// The image of each library.
  public record Labs(Lab adf4j, Lab otlp4j, Lab lucene) {}

  /// adf4j on a sample or a public Confluence page.
  public static Trial adf4j(Labs labs) {
    return new Trial("adf-bench", AdfBench.VIEW, "adf4j", labs.adf4j(), AdfBench::still);
  }

  /// otlp4j between a shop and its backend.
  public static Trial otlp4j(Labs labs) {
    return new Trial("otlp-bench", OtlpBench.VIEW, "otlp4j", labs.otlp4j(), OtlpBench::still);
  }

  /// Lucene on this site. `index` is what [SearchIndex#write] made of it, and is downloaded too.
  public static Trial lucene(Labs labs, byte[] index) {
    var opened = SearchIndex.read(index);
    var bytes = labs.lucene().bytes() + index.length;
    return new Trial(
        "search-bench",
        SearchBench.VIEW,
        "Lucene",
        new Lab(labs.lucene().bundle(), bytes),
        start -> SearchBench.still(opened, start));
  }

  @Override
  public String scopeName() {
    return "trial";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope.root(Look.gutter()).select(":scope > div", Look.column());
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    if (view.equals(OtlpBench.VIEW)) {
      context.contributeWorker(
          ScriptModule.fromResource(
              "otlp-size", Trial.class, "/dev/nthings/site/scripts/otlp-size.js"));
    }
    // What is on a bench is a sample, and not what a page is about.
    return DocumentElement.of(div().attr("class", "experiment").boolAttr("data-search-ignore"))
        .child(
            Documents.wasmMount(
                host,
                view,
                lab.bundle(),
                WasmActivation.PRESS,
                still.apply(new Starter(library, lab.bytes()))));
  }

  /// The button that starts the library, and the line that fills while it arrives.
  private record Starter(String library, long bytes) implements Scope {
    @Override
    public String scopeName() {
      return "starter";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.flex().flexWrap().itemsCenter().gap(rem(0.875)))
          .select(":scope p", s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope:not([data-tessera-loading] *) .busy, :scope:is([data-tessera-loading] *) .idle",
              s -> s.hidden())
          .select(":scope button", Actions.PRIMARY)
          .select(
              ":scope button:disabled",
              s ->
                  s.bg(CssColor.transparent())
                      .borderColor(Tokens.BORDER_SUBTLE)
                      .textColor(Tokens.TEXT_MUTED)
                      .cursor(Cursor.NOT_ALLOWED))
          .select(
              ":scope .line",
              s ->
                  s.absolute()
                      .insetInlineStart(zero())
                      .insetBlockEnd(px(-3))
                      .blockSize(px(4))
                      .inlineSize(WasmBundle.PROGRESS)
                      .bg(Look.SIGNAL));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div(
          p(
                  span(Math.round(bytes / 100_000.0) / 10.0 + " MB before compression")
                      .attr("class", "idle"),
                  span("Downloading Java\u2026").attr("class", "busy"))
              .role(Role.STATUS),
          Documents.wasmStart("Run " + library + " here").id(BenchFrame.STATE),
          div().attr("class", "line").ariaHidden(true));
    }
  }
}
