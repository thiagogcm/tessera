package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A code sample with a button that copies it. A `compiled` one describes its names.
public record Code(String language, String code, @Nullable Compiled compiled)
    implements DocumentScope {

  /// The names in an example, which was compiled with the code of `commit`.
  public record Compiled(List<Name> names, String commit, String url, List<Link> types) {
    /// Whether the example shows what the compiler rejects.
    private boolean isRejected() {
      return names.stream().anyMatch(name -> name.symbol().card().isMistake());
    }
  }

  /// A use of `symbol` from `start` to `end` in the code. The `first` one on the page is a tab
  /// stop.
  public record Name(int start, int end, Symbols.Symbol symbol, boolean first) {}

  private static final PageScript COPY =
      PageScript.fromResource("copy-code", Code.class, "/dev/nthings/site/scripts/copy.js");

  @Override
  public String scopeName() {
    return "code";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.my(rem(1.5)))
        .select(
            ":scope > .tools",
            s ->
                s.flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(rem(0.5))
                    .py(rem(0.375))
                    .px(rem(0.75))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .typography(Look.LABEL))
        .select(
            ":scope .language",
            s ->
                s.me(CssLength.auto())
                    .fontFamily(Tokens.FONT_MONO)
                    .fontSize(rem(0.75))
                    .textColor(Tokens.TEXT_MUTED)
                    .overflowWrapAnywhere())
        .select(
            ":scope .compiled",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(rem(0.5))
                    .mt(rem(0.375))
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .fontStretch(92)
                    .textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope .compiled::before",
            s ->
                s.content(CssContent.empty())
                    .inlineSize(rem(0.4375))
                    .blockSize(rem(0.4375))
                    .bg(Look.SIGNAL_LINE)
                    .rounded(CssLength.pct(50)))
        .select(
            ":scope .api",
            s ->
                s.typography(Look.LABEL)
                    .flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(rem(0.5))
                    .mt(rem(0.625)))
        .select(
            ":scope .api a",
            s ->
                s.fontFamily(Tokens.FONT_MONO)
                    .fontSize(rem(0.75))
                    .overflowWrapAnywhere()
                    .py(rem(0.5))
                    .px(rem(0.5))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .rounded(Tokens.RADIUS_SM))
        .select(":scope .rejected::before", s -> s.bg(Tokens.STATUS_DANGER))
        .select(
            ":scope .tools button",
            s ->
                s.styles(Look.button())
                    .px(rem(0.625))
                    .py(rem(0.375))
                    .bg(Tokens.SURFACE_CARD)
                    .rounded(Tokens.RADIUS_SM))
        .select(":scope .tools button:is([data-copied],[aria-pressed=true])", Look.lit());
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(COPY);
    var block =
        CodeBlock.of(code)
            .plain()
            .onlyIf(!language.isEmpty(), b -> b.language(language))
            .scopeStyles(scope ->
                scope
                    .root(s ->
                        s.my(CssLength.zero())
                            .rounded(CssLength.zero())
                            .borderBlockStart(Border.none()))
                    .part(CodeBlock.PRE, s -> s.fontSize(rem(0.8125)))
                    .part(CodeBlock.LINE, s -> s.px(rem(0.875))));
    var tools =
        div(
                span(language.isBlank() ? "text" : language).attr("class", "language"),
                button("Wrap")
                    .attr("type", "button")
                    .ariaPressed(false)
                    .boolAttr("data-wrap")
                    .boolAttr("hidden"),
                button("Copy")
                    .attr("type", "button")
                    .boolAttr("data-copy")
                    .boolAttr("hidden")
                    .ariaLive(AriaLive.POLITE))
            .attr("class", "tools")
            .boolAttr("data-search-ignore");
    var element = div(tools, block).boolAttr("data-example");
    if (compiled != null) {
      for (var name : compiled.names()) {
        block.annotate(name.start(), name.end(), name.symbol().name(name.first()));
      }
      element
          .group(Symbols.EXAMPLE)
          .child(
              p(span(
                      text(
                          compiled.isRejected()
                              ? "Rejected by the compiler with "
                              : "Compiled with "),
                      a(compiled.url(), compiled.commit())))
                  .boolAttr("data-search-ignore")
                  .attr("class", compiled.isRejected() ? "compiled rejected" : "compiled"));
      if (!compiled.types().isEmpty()) {
        element.child(
            p(strong("API"))
                .attr("class", "api")
                .boolAttr("data-search-ignore")
                .children(compiled.types().stream().map(type -> a(type.href(), type.label()))));
      }
    }
    return DocumentElement.of(element);
  }
}
