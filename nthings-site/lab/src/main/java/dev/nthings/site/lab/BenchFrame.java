package dev.nthings.site.lab;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.SharedView.Controls;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.Border;
import java.util.function.Supplier;

/// The parts every bench has: its bar, its status and its buttons.
public final class BenchFrame {
  /// What the control that starts a bench turns into: the status, which takes over its focus.
  public static final ElementRef STATE = ElementRef.page("bench-state");

  private BenchFrame() {}

  /// The status of a running bench.
  public static TagElement status(String text) {
    return div(strong("Java is running here"), span(text))
        .id(STATE)
        .tabIndex(-1)
        .attr("class", "status");
  }

  public static TagElement choice(String label) {
    return button(label).attr("type", "button");
  }

  /// Controls that only make sense once the bench runs, such as a brush or a filter.
  public static IntoElement interactive(Controls wiring, Supplier<? extends IntoElement> content) {
    return wiring.bind(() -> empty(), _ -> LiveContent.of(content.get()));
  }

  /// A table that may be wider than its place. The keyboard reaches it, so it can scroll.
  public static TagElement scroller(String label, IntoElement table) {
    return div(table).role(Role.REGION).ariaLabel(label).tabIndex(0).attr("class", "sideways");
  }

  /// The heading of a column of a table.
  public static TagElement column(String name) {
    return th(name).attr("scope", "col");
  }

  /// The size of code blocks beside other things: small, and without the space around the code.
  public static ComponentStyle.Block<CodeBlock> compactCode() {
    return scope ->
        scope.root(s -> s.my(CssLength.zero())).part(CodeBlock.PRE, s -> s.fontSize(rem(0.8125)));
  }

  /// The look of the parts above, in the scope of a bench.
  public static void style(ScopeStyle scope) {
    scope
        .select(
            ":scope button",
            s -> s.styles(Look.button()).px(rem(0.75)).py(rem(0.4375)).bg(CssColor.transparent()))
        .select(":scope button[aria-current]", Look.lit())
        .select(
            ":scope button[aria-pressed=\"true\"]",
            s -> s.bg(Look.RULE).textColor(Tokens.SURFACE_CANVAS).borderColor(Look.RULE))
        .select(
            ":scope button:disabled",
            s -> s.textColor(Tokens.TEXT_MUTED).opacity(0.6).cursor(Cursor.DEFAULT))
        .select(
            ":scope button[aria-current]:disabled", s -> s.textColor(Look.SIGNAL_INK).opacity(1))
        .select(
            ":scope button[aria-pressed=\"true\"]:disabled",
            s -> s.textColor(Tokens.SURFACE_CANVAS).opacity(1))
        .select(
            ":scope .bar",
            s ->
                s.relative()
                    .flex()
                    .flexWrap()
                    .itemsCenter()
                    .justifyBetween()
                    .gap(rem(1))
                    .minBlockSize(rem(4))
                    .pb(rem(1))
                    .mb(rem(1.5))
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
        .select(
            ":scope .status",
            s ->
                s.typography(Look.LABEL)
                    .flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(rem(0.875))
                    .textColor(Tokens.TEXT_MUTED)
                    .tabularNums())
        .select(
            ":scope .status strong",
            s ->
                s.rounded(Tokens.RADIUS_MD)
                    .bg(Look.SIGNAL)
                    .textColor(Look.SIGNAL_INK)
                    .px(rem(0.75))
                    .py(rem(0.4375)));
  }
}
