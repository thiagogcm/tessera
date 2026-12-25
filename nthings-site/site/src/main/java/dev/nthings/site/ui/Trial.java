package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.AdfBench;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;

/// adf4j at work on a document. The page carries the bench as markup, and the visitor decides
/// whether to download the library that brings it to life. `opener` says whether the bench can also
/// open a page from Confluence.
public record Trial(Lab lab, boolean opener) implements DocumentScope {

  /// The browser image and what it weighs on the wire, in megabytes.
  public record Lab(WasmBundle bundle, double megabytes) {}

  @Override
  public String scopeName() {
    return "trial";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3))))
        .select(":scope > div", s -> s.maxInlineSize(Look.PAGE).mx(CssLength.auto()));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    return DocumentElement.of(div())
        .child(
            Documents.wasmMount(
                "adf-bench",
                opener ? "adf" : "adf-sample",
                lab.bundle(),
                WasmActivation.PRESS,
                AdfBench.still(new Starter(lab.megabytes()))));
  }

  /// The button that starts the library, and the line that fills while it arrives.
  private record Starter(double megabytes) implements Scope {
    @Override
    public String scopeName() {
      return "starter";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.flex().flexWrap().itemsCenter().gap(rem(0.875)))
          .select(":scope p", s -> s.styles(Look.label()).textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope:not([data-tessera-loading] *) .busy, :scope:is([data-tessera-loading] *) .idle",
              s -> s.hidden())
          .select(
              ":scope button",
              s ->
                  s.styles(Look.label())
                      .fontSize(rem(1))
                      .fontWeight(680)
                      .px(rem(1.125))
                      .py(rem(0.625))
                      .bg(Look.SIGNAL)
                      .textColor(Look.SIGNAL_INK)
                      .border(Border.none())
                      .cursor(Cursor.POINTER))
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
                  span(Math.round(megabytes) + " MB of Java, downloaded once")
                      .attr("class", "idle"),
                  span("Downloading Java\u2026").attr("class", "busy"))
              .role(Role.STATUS),
          button("Run adf4j here").id(AdfBench.STATE).attr("type", "button"),
          div().attr("class", "line").ariaHidden(true));
    }
  }
}
