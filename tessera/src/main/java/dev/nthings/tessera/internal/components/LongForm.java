package dev.nthings.tessera.internal.components;

import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Tokens;
import java.util.function.BiConsumer;

/// The column of long-form text that `Prose` and `DocLayout` share, so text such as a Markdown body
/// reads the same in both.
public final class LongForm {

  /// A column no wider than a comfortable line. Its blocks are spaced by margins, which collapse:
  /// of two neighbors, the one that asks for more space decides.
  public static final StyleBlock COLUMN =
      s ->
          s.inlineSize(CssLength.pct(100))
              .maxInlineSize(CssLength.ch(75))
              .textColor(Tokens.TEXT_PRIMARY)
              .lineHeight(1.75);

  /// An element without styles of its own, from a class or a component scope.
  private static final String PLAIN = ":not([class], [data-scope])";

  /// The element around a formula on a line of its own. It scrolls in place of the formula, because
  /// Firefox ignores `overflow` on `math`.
  private static final String FORMULA =
      " :is(div, p)" + PLAIN + ":has(> math[display=block]:only-child)";

  private LongForm() {}

  /// Spaces the blocks placed directly in `column`, a selector, and the headings, paragraphs,
  /// lists, quotes and rules at any depth below it, and gives lists room for their markers. Except
  /// for headings, elements with a class attribute and component hosts keep their own styles.
  public static void flow(String column, BiConsumer<String, StyleBlock> select) {
    // No specificity, so that the margins of a component host win.
    select.accept(":where(" + column + " > *)", s -> s.mb(Tokens.SPACE_6));
    select.accept(":where(" + column + ") > section", s -> s.my(Tokens.SPACE_10));
    // The text in a plain section has margins of its own.
    select.accept(column + " > section" + PLAIN, s -> s.my(CssLength.px(0)));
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
    // The padding keeps tall symbols inside the box.
    select.accept(
        column + FORMULA,
        s -> s.my(Tokens.SPACE_4).py(Tokens.SPACE_1).overflow(Overflow.AUTO, Overflow.HIDDEN));
    heading(column, select, 1, CssLength.rem(2.5), Tokens.SPACE_4, 1.2);
    heading(column, select, 2, CssLength.rem(2.25), Tokens.SPACE_3, 1.3);
    heading(column, select, 3, CssLength.rem(1.75), Tokens.SPACE_2, 1.4);
    heading(column, select, 4, CssLength.rem(1.5), Tokens.SPACE_2, 1.4);
    heading(column, select, 5, Tokens.SPACE_6, Tokens.SPACE_1, 1.5);
    heading(column, select, 6, Tokens.SPACE_6, Tokens.SPACE_1, 1.5);
    // The column itself decides the space around its text. The doubled pseudo-classes outrank the
    // rules above.
    var first = ":first-child:first-child";
    select.accept(
        column + " > " + first + ", " + column + " > section" + PLAIN + ":first-child > " + first,
        s -> s.mt(CssLength.px(0)));
    select.accept(column + " > :last-child:last-child", s -> s.mb(CssLength.px(0)));
  }

  /// The rules for paper, which cannot scroll, with the arguments of [#flow].
  public static void print(String column, BiConsumer<String, StyleBlock> select) {
    select.accept(column + FORMULA, s -> s.overflow(Overflow.VISIBLE));
  }

  private static void heading(
      String column,
      BiConsumer<String, StyleBlock> select,
      int level,
      CssLength above,
      CssLength below,
      double lineHeight) {
    select.accept(
        column + " h" + level,
        s -> s.styles(headingScale(level)).mt(above).mb(below).lineHeight(lineHeight));
  }

  /// The type scale of headings in document content. No level is smaller than the text below it:
  /// the last two differ from it by weight and color.
  public static StyleBlock headingScale(int level) {
    return switch (level) {
      case 1 -> s -> s.fontSize(CssLength.rem(2)).fontWeight(700);
      case 2 -> s -> s.fontSize(Tokens.FONT_SIZE_2XL).fontWeight(700);
      case 3 -> s -> s.fontSize(Tokens.FONT_SIZE_XL).fontWeight(600);
      case 4 -> s -> s.fontSize(Tokens.FONT_SIZE_LG).fontWeight(600);
      case 5 -> s -> s.fontSize(Tokens.FONT_SIZE_MD).fontWeight(700);
      case 6 -> s -> s.fontSize(Tokens.FONT_SIZE_MD).fontWeight(600).textColor(Tokens.TEXT_MUTED);
      default -> throw new IllegalArgumentException("Heading level must be 1 to 6: " + level);
    };
  }
}
