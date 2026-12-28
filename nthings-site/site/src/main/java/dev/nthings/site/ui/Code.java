package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.components.CodeControls;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A code sample with wrap and copy controls. A `compiled` one describes its names.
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

  @Override
  public String scopeName() {
    return "code";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.my(rem(1.5)))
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
        .select(":scope .rejected::before", s -> s.bg(Tokens.STATUS_DANGER));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    var block =
        CodeBlock.of(code)
            .plain()
            .filename(language.isBlank() ? "text" : language)
            .onlyIf(!language.isEmpty(), b -> b.language(language))
            .scopeStyles(scope ->
                scope
                    .root(s -> s.my(CssLength.zero()).rounded(CssLength.zero()))
                    .part(
                        CodeBlock.HEADER,
                        s ->
                            s.py(rem(0.375))
                                .px(rem(0.75))
                                .typography(Look.LABEL)
                                .fontFamily(Tokens.FONT_MONO))
                    .part(CodeBlock.TOOLBAR, s -> s.gap(rem(0.5)))
                    .select(":scope button[aria-pressed=true]", Look.lit())
                    .part(CodeBlock.PRE, s -> s.fontSize(rem(0.8125)))
                    .part(CodeBlock.LINE, s -> s.px(rem(0.875))));
    var host = div().boolAttr("data-example").boolAttr("data-search-ignore");
    if (compiled != null) {
      host.group(Symbols.EXAMPLE);
      for (var name : compiled.names()) {
        block.annotate(name.start(), name.end(), name.symbol().name(name.first()));
      }
    }
    var element = DocumentElement.of(host, CodeControls.of(block).wrapButton().copyButton());
    if (compiled != null) {
      element.child(
          p(span(
                  text(compiled.isRejected() ? "Rejected by the compiler with " : "Compiled with "),
                  a(compiled.url(), compiled.commit())))
              .attr("class", compiled.isRejected() ? "compiled rejected" : "compiled"));
      if (!compiled.types().isEmpty()) {
        element.child(
            p(strong("API"))
                .attr("class", "api")
                .children(compiled.types().stream().map(type -> a(type.href(), type.label()))));
      }
    }
    return element;
  }
}
