package dev.nthings.tessera.internal.components;

import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Tokens;
import java.util.function.BiConsumer;

/// The column of long-form text that `Prose` and `DocLayout` share, so text such as a Markdown body
/// reads the same in both.
public final class LongForm {

  /// A column of blocks, no wider than a comfortable line.
  public static final StyleBlock COLUMN =
      s ->
          s.flex()
              .flexCol()
              .gap(Tokens.SPACE_10)
              .inlineSize(CssLength.pct(100))
              .maxInlineSize(CssLength.ch(75))
              .textColor(Tokens.TEXT_PRIMARY)
              .lineHeight(1.75);

  /// An element without styles of its own, from a class or a component scope.
  private static final String PLAIN = ":not([class], [data-scope])";

  private LongForm() {}

  /// Spaces the paragraphs, lists, quotes and rules at any depth below `column`, a selector, and
  /// gives lists room for their markers. Elements with a class attribute and component hosts keep
  /// their own styles.
  public static void flow(String column, BiConsumer<String, StyleBlock> select) {
    select.accept(
        column + " p" + PLAIN, s -> s.mb(CssLength.rem(1.125)).fontSize(Tokens.FONT_SIZE_MD));
    select.accept(column + " :is(ul, ol)" + PLAIN, s -> s.ps(Tokens.SPACE_6).mb(Tokens.SPACE_5));
    select.accept(column + " li > :is(ul, ol)" + PLAIN, s -> s.mb(CssLength.px(0)));
    select.accept(
        column + " blockquote" + PLAIN,
        s ->
            s.borderInlineStart(Border.solid(CssLength.px(3), Tokens.ACCENT_PRIMARY))
                .ps(Tokens.SPACE_4)
                .py(Tokens.SPACE_1)
                .my(Tokens.SPACE_6)
                .textColor(Tokens.TEXT_MUTED));
    select.accept(
        column + " hr" + PLAIN,
        s ->
            s.border(Border.none())
                .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                .my(CssLength.rem(2.25)));
  }
}
