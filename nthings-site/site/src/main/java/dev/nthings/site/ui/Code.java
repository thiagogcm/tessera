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

/// A code sample with a button that copies it.
public record Code(String language, String code) implements DocumentScope {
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
    var block = CodeBlock.of(code).plain();
    return DocumentElement.of(
        div(
            language.isEmpty() ? block : block.language(language),
            button("Copy").attr("type", "button").attr("data-copy", "")));
  }
}
