package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.CodeBlock;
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
  public record Compiled(List<Name> names, String commit, String url) {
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
        .root(s ->
            s.relative()
                .my(rem(1.5))
                .customProperty(CustomProperty.named(Tokens.FONT_SIZE_SM.name()), rem(0.8125)))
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
        .select(":scope .rejected::before", s -> s.bg(Tokens.STATUS_DANGER))
        .select(
            ":scope > button",
            s ->
                s.absolute()
                    .insetBlockStart(rem(0.4375))
                    .insetInlineEnd(rem(0.4375))
                    .styles(Look.label())
                    .px(rem(0.625))
                    .py(rem(0.3125))
                    .bg(Tokens.SURFACE_CARD)
                    .textColor(Tokens.TEXT_MUTED)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .rounded(Tokens.RADIUS_SM)
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .select(
            ":scope > button[data-copied]",
            s -> s.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK).borderColor(Look.SIGNAL));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(COPY);
    var block = CodeBlock.of(code).plain().onlyIf(!language.isEmpty(), b -> b.language(language));
    var element = div(block, button("Copy").attr("type", "button").attr("data-copy", ""));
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
                  .attr("class", compiled.isRejected() ? "compiled rejected" : "compiled"));
    }
    return DocumentElement.of(element);
  }
}
