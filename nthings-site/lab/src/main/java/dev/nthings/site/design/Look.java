package dev.nthings.site.design;

import static dev.nthings.tessera.css.CssColor.lightDark;
import static dev.nthings.tessera.css.CssColor.oklch;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssImage.Stop;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Typography;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/// The night sky and its daylight counterpart, shared by the site and the Java tools. The brightest
/// mint is reserved for actions and active selections.
public final class Look {

  /// The family of text and headings, whose width axis goes from condensed to expanded.
  public static final String SANS = "Archivo";

  public static final String MONO = "Martian Mono";

  public static final DesignToken.Color SIGNAL =
      new DesignToken.Color("signal", oklch(90, 0.123, 174));

  public static final DesignToken.Color SIGNAL_LINE =
      new DesignToken.Color("signal-line", lightDark(oklch(49, 0.11, 178), oklch(90, 0.123, 174)));

  /// Text on [#SIGNAL].
  public static final DesignToken.Color SIGNAL_INK =
      new DesignToken.Color("signal-ink", oklch(22, 0.04, 199));

  public static final DesignToken.Color TRACE =
      new DesignToken.Color("trace", lightDark(oklch(51, 0.125, 240), oklch(73, 0.118, 236)));

  public static final DesignToken.Color PAD =
      new DesignToken.Color("pad", lightDark(oklch(28, 0.036, 254), oklch(81, 0.11, 299)));

  public static final DesignToken.Color PACKAGE =
      new DesignToken.Color("package", lightDark(oklch(100, 0, 0), oklch(16, 0.029, 257)));

  public static final DesignToken.Color PACKAGE_EDGE =
      new DesignToken.Color("package-edge", lightDark(oklch(28, 0.036, 254), oklch(39, 0.04, 255)));

  /// The points of the drawing grid.
  public static final DesignToken.Color GRID =
      new DesignToken.Color("grid", lightDark(oklch(87, 0.025, 252), oklch(31, 0.036, 260)));

  public static final DesignToken.Color RULE =
      new DesignToken.Color("rule", lightDark(oklch(28, 0.036, 254), oklch(88, 0.03, 240)));

  /// The step of the drawing grid.
  public static final CssLength STEP = rem(1);

  /// The widest a page's content gets.
  private static final CssLength PAGE = rem(80);

  /// How the site writes a date.
  public static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

  private Look() {}

  public static Theme theme() {
    return Theme.defaults()
        .with(SIGNAL, SIGNAL.defaultValue())
        .with(SIGNAL_LINE, SIGNAL_LINE.defaultValue())
        .with(SIGNAL_INK, SIGNAL_INK.defaultValue())
        .with(TRACE, TRACE.defaultValue())
        .with(PAD, PAD.defaultValue())
        .with(PACKAGE, PACKAGE.defaultValue())
        .with(PACKAGE_EDGE, PACKAGE_EDGE.defaultValue())
        .with(GRID, GRID.defaultValue())
        .with(RULE, RULE.defaultValue())
        .with(
            Tokens.FONT_BODY,
            FontStack.of(
                FontStack.named(SANS), FontStack.Generic.SYSTEM_UI, FontStack.Generic.SANS_SERIF))
        .with(
            Tokens.FONT_MONO,
            FontStack.of(
                FontStack.named(MONO), FontStack.Generic.UI_MONOSPACE, FontStack.Generic.MONOSPACE))
        .with(Tokens.FONT_SIZE_MD, rem(1.0625))
        .with(Tokens.LINE_HEIGHT_BODY, CssNumber.of(1.6))
        .with(Tokens.RADIUS_SM, px(7))
        .with(Tokens.RADIUS_MD, px(11))
        .with(Tokens.RADIUS_LG, px(16))
        .with(Tokens.RADIUS_XL, px(22))
        .with(Tokens.SURFACE_CANVAS, lightDark(oklch(97.7, 0.009, 237), oklch(15, 0.026, 260)))
        .with(Tokens.SURFACE_CARD, lightDark(oklch(99.7, 0.003, 245), oklch(21, 0.031, 258)))
        .with(Tokens.SURFACE_SUBTLE, lightDark(oklch(94, 0.016, 238), oklch(24.5, 0.036, 254)))
        .with(Tokens.TEXT_PRIMARY, lightDark(oklch(23, 0.04, 261), oklch(98, 0.005, 240)))
        .with(Tokens.TEXT_MUTED, lightDark(oklch(43, 0.044, 258), oklch(80, 0.025, 249)))
        .with(Tokens.BORDER_SUBTLE, lightDark(oklch(84, 0.024, 241), oklch(33.5, 0.035, 252)))
        .with(Tokens.ACCENT_PRIMARY, lightDark(oklch(45, 0.097, 190), oklch(69.5, 0.112, 174)))
        .with(Tokens.SYNTAX_COMMENT, lightDark(oklch(47, 0.03, 255), oklch(76, 0.04, 245)))
        .with(Tokens.SYNTAX_KEYWORD, lightDark(oklch(47, 0.17, 262), oklch(83, 0.09, 240)))
        .with(Tokens.SYNTAX_STRING, lightDark(oklch(45, 0.09, 172), oklch(86, 0.085, 172)))
        .with(Tokens.SYNTAX_CONSTANT, lightDark(oklch(46, 0.12, 60), oklch(85, 0.1, 86)))
        .with(Tokens.SYNTAX_TYPE, lightDark(oklch(40, 0.09, 230), oklch(88, 0.06, 210)))
        .with(Tokens.SYNTAX_FUNCTION, lightDark(oklch(25, 0.065, 262), oklch(96, 0.012, 235)))
        .with(Tokens.SYNTAX_PROPERTY, lightDark(oklch(44, 0.12, 250), oklch(84, 0.07, 225)))
        .with(Tokens.SYNTAX_TAG, lightDark(oklch(47, 0.17, 262), oklch(83, 0.09, 240)))
        .with(Tokens.SYNTAX_META, lightDark(oklch(46, 0.12, 60), oklch(85, 0.1, 86)));
  }

  /// What no component owns.
  public static void document(ScopeStyle document) {
    document
        .root(s ->
            s.scrollPaddingBlockStart(rem(6))
                .scrollbarColor(TRACE, Tokens.SURFACE_CANVAS)
                .on(Media.MOTION_SAFE, m -> m.scrollBehaviorSmooth()))
        .select("body", s -> s.minBlockSize(CssLength.dvh(100)).flex().flexCol())
        .select("::selection", s -> s.bg(SIGNAL).textColor(SIGNAL_INK))
        .select(":where(a)", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ":where(a,button,summary,input,textarea,[tabindex])",
            s -> s.on(State.FOCUS_VISIBLE, f -> f.focusRing(Tokens.ACCENT_PRIMARY)))
        .select(":where(code,kbd,pre,samp)", s -> s.fontStretch(80))
        .select(":where(h1,h2,h3,h4)", HEADING);
  }

  public static final Typography HEADING =
      Typography.empty()
          .weight(620)
          .stretch(102)
          .tracking(CssLength.em(-0.035))
          .lineHeight(1.15)
          .wrap(TextWrap.BALANCE);

  /// A small label, condensed so that it stays on one line.
  public static final Typography LABEL =
      Typography.empty().size(Tokens.FONT_SIZE_SM).weight(540).lineHeight(1.3);

  /// A quiet control. Its padding and background are up to where it sits.
  public static StyleBlock button() {
    return s ->
        s.typography(LABEL)
            .textColor(Tokens.TEXT_MUTED)
            .border(Border.hairline(Tokens.BORDER_SUBTLE))
            .rounded(Tokens.RADIUS_MD)
            .cursor(Cursor.POINTER)
            .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY));
  }

  /// A control that is live.
  public static StyleBlock lit() {
    return s -> s.bg(SIGNAL).textColor(SIGNAL_INK).borderColor(SIGNAL);
  }

  /// The space beside the content of a page, in a wide part of it.
  public static StyleBlock gutter() {
    return s -> s.px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3)));
  }

  /// The column of a page's content, between two gutters.
  public static StyleBlock column() {
    return s -> s.maxInlineSize(PAGE).mx(CssLength.auto());
  }

  /// A wide table or drawing that scrolls sideways, with an edge that shows while there is more.
  public static StyleBlock sideways() {
    return s ->
        s.overflowX(Overflow.AUTO).animation(Animation.ownScroll(MORE).along(TimelineAxis.INLINE));
  }

  private static final Keyframes MORE =
      Keyframes.named("more-sideways")
          .start(s -> s.shadow(Shadow.inset(CssLength.zero(), px(0), px(0), TRACE).offsetX(px(-5))))
          .at(
              92,
              s -> s.shadow(Shadow.inset(CssLength.zero(), px(0), px(0), TRACE).offsetX(px(-5))))
          .end(s -> s.shadow(Shadow.inset(CssLength.zero(), px(0), px(0), TRACE).offsetX(px(0))));

  /// The points of the drawing grid, [#STEP] apart.
  public static StyleBlock grid() {
    return s ->
        s.backgroundImage(
                CssImage.radialGradient(
                    new Stop(GRID, px(1)), new Stop(CssColor.transparent(), px(1.5))))
            .backgroundSize(STEP, STEP);
  }
}
