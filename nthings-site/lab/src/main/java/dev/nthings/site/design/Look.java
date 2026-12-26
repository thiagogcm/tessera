package dev.nthings.site.design;

import static dev.nthings.tessera.css.CssColor.lightDark;
import static dev.nthings.tessera.css.CssColor.oklch;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.BlendMode;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssImage.Stop;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.CssShape;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Easing;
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

/// One drawing in two states. The light scheme is the datasheet and schematic: ink and blue wires
/// on cool paper. The dark scheme is the board made from it: copper under a blue solder mask, gold
/// pads and black packages. Lime marks one thing in both, the live signal: what is selected,
/// current or running.
public final class Look {

  /// The family of text and headings, whose width axis goes from condensed to expanded.
  public static final String SANS = "Archivo";

  public static final String MONO = "Martian Mono";

  /// The lime of the logo, for what is live.
  public static final DesignToken.Color SIGNAL =
      new DesignToken.Color("signal", oklch(88.5, 0.155, 122));

  /// [#SIGNAL] as a line, which paper needs darker than a fill to be seen.
  public static final DesignToken.Color SIGNAL_LINE =
      new DesignToken.Color(
          "signal-line", lightDark(oklch(58, 0.15, 128), oklch(88.5, 0.155, 122)));

  /// Text on [#SIGNAL].
  public static final DesignToken.Color SIGNAL_INK =
      new DesignToken.Color("signal-ink", oklch(24, 0.065, 262));

  /// A wire of the schematic, or a copper trace under the mask.
  public static final DesignToken.Color TRACE =
      new DesignToken.Color("trace", lightDark(oklch(60, 0.145, 255), oklch(61, 0.125, 253)));

  /// The end of a wire, or a gold pad.
  public static final DesignToken.Color PAD =
      new DesignToken.Color("pad", lightDark(oklch(27, 0.07, 262), oklch(83, 0.105, 88)));

  /// The body of a part: an outlined symbol, or a black package.
  public static final DesignToken.Color PACKAGE =
      new DesignToken.Color("package", lightDark(oklch(100, 0, 0), oklch(16.5, 0.03, 262)));

  public static final DesignToken.Color PACKAGE_EDGE =
      new DesignToken.Color("package-edge", lightDark(oklch(27, 0.07, 262), oklch(50, 0.055, 256)));

  /// The points of the drawing grid.
  public static final DesignToken.Color GRID =
      new DesignToken.Color("grid", lightDark(oklch(87, 0.025, 252), oklch(33, 0.085, 257)));

  /// Heavy rules that open a section, as in a datasheet.
  public static final DesignToken.Color RULE =
      new DesignToken.Color("rule", lightDark(oklch(27, 0.07, 262), oklch(88, 0.03, 240)));

  /// The step of the drawing grid.
  public static final CssLength STEP = rem(1);

  /// The widest a page's content gets.
  private static final CssLength PAGE = rem(80);

  /// How the site writes a date.
  public static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

  private static final String PICTURE = ":root:active-view-transition-type(color-scheme)";
  private static final CssDuration CHANGE = CssDuration.ms(700);
  private static final CssLength ACROSS = CssLength.dvw(100).plus(CssLength.dvh(100));
  private static final CssLength SLIT = px(10);

  /// The new scheme, up to a diagonal that crosses the window from its top left.
  private static final Keyframes UNCOVER =
      Keyframes.named("scheme-uncover")
          .start(s -> s.clipPath(corner(CssLength.zero())))
          .end(s -> s.clipPath(corner(ACROSS)));

  /// The old scheme, past the same diagonal and a slit of light.
  private static final Keyframes COVER =
      Keyframes.named("scheme-cover")
          .start(s -> s.clipPath(rest(CssLength.zero())))
          .end(s -> s.clipPath(rest(ACROSS.plus(SLIT))));

  private Look() {}

  private static CssShape corner(CssLength edge) {
    var zero = CssLength.zero();
    return CssShape.polygon(
        new CssShape.Point(zero, zero),
        new CssShape.Point(edge, zero),
        new CssShape.Point(zero, edge));
  }

  private static CssShape rest(CssLength edge) {
    var zero = CssLength.zero();
    var far = ACROSS.plus(ACROSS);
    return CssShape.polygon(
        new CssShape.Point(edge, zero),
        new CssShape.Point(far, zero),
        new CssShape.Point(far, far),
        new CssShape.Point(zero, far),
        new CssShape.Point(zero, edge));
  }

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
        .with(Tokens.RADIUS_SM, px(2))
        .with(Tokens.RADIUS_MD, px(3))
        .with(Tokens.RADIUS_LG, px(4))
        .with(Tokens.RADIUS_XL, px(6))
        .with(Tokens.SURFACE_CANVAS, lightDark(oklch(98.3, 0.005, 250), oklch(25, 0.078, 258)))
        .with(Tokens.SURFACE_CARD, lightDark(oklch(100, 0, 0), oklch(21, 0.062, 259)))
        .with(Tokens.SURFACE_SUBTLE, lightDark(oklch(95.3, 0.012, 250), oklch(29.5, 0.083, 258)))
        .with(Tokens.TEXT_PRIMARY, lightDark(oklch(25, 0.065, 262), oklch(96, 0.012, 235)))
        .with(Tokens.TEXT_MUTED, lightDark(oklch(45, 0.055, 258), oklch(81, 0.045, 245)))
        .with(Tokens.BORDER_SUBTLE, lightDark(oklch(84, 0.03, 252), oklch(45, 0.08, 256)))
        .with(Tokens.ACCENT_PRIMARY, lightDark(oklch(52, 0.165, 256), oklch(69.5, 0.13, 245)))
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
        // The scheme changes along a diagonal, like the edge of a mask pulled off a board.
        .select(PICTURE + "::view-transition", s -> s.bg(SIGNAL))
        .select(
            PICTURE + "::view-transition-new(root)",
            s ->
                s.mixBlendMode(BlendMode.NORMAL)
                    .animation(Animation.of(UNCOVER, CHANGE, Easing.easeInOut())))
        .select(
            PICTURE + "::view-transition-old(root)",
            s ->
                s.mixBlendMode(BlendMode.NORMAL)
                    .animation(Animation.of(COVER, CHANGE, Easing.easeInOut())))
        .select("::selection", s -> s.bg(SIGNAL).textColor(SIGNAL_INK))
        .select(":where(a)", s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(
            ":where(a,button,summary,input,textarea,[tabindex])",
            s -> s.on(State.FOCUS_VISIBLE, f -> f.focusRing(Tokens.ACCENT_PRIMARY)))
        .select(":where(code,kbd,pre,samp)", s -> s.fontStretch(80))
        .select(":where(h1,h2,h3,h4)", HEADING);
  }

  /// Expanded and heavy, like the marking on a package.
  public static final Typography HEADING =
      Typography.empty()
          .weight(680)
          .stretch(114)
          .tracking(CssLength.em(-0.018))
          .lineHeight(1.15)
          .wrap(TextWrap.BALANCE);

  /// A small label, condensed so that it stays on one line.
  public static final Typography LABEL =
      Typography.empty().size(Tokens.FONT_SIZE_SM).stretch(94).weight(560).lineHeight(1.3);

  /// A quiet control. Its padding and background are up to where it sits.
  public static StyleBlock button() {
    return s ->
        s.typography(LABEL)
            .textColor(Tokens.TEXT_MUTED)
            .border(Border.hairline(Tokens.BORDER_SUBTLE))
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
