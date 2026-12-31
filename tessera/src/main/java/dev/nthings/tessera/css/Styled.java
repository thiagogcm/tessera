package dev.nthings.tessera.css;

import java.util.function.BiConsumer;
import java.util.function.Function;

/// Fluent, typed styling shared by element builders and [Declarations]. Each method writes one
/// declaration (or a small fixed group) and returns the receiver; it takes the value category its
/// property accepts ([CssLength], [CssColor], [Border], ...), so a color cannot be passed where a
/// length belongs. The last call wins, and a shorthand removes the longhands it covers.
///
/// The methods, by concern:
///
/// - Layout: `flex`, `inlineFlex`, `grid`, `block`, `inlineBlock`, `hidden`,
///   `flexRow`/`flexCol`/`flexWrap`, `items*`, `justify*`, `flexGrow`/`flexShrink`/`flexBasis`,
///   `gridColumns`/`gridRows`/`gridColumn`/`gridRow`/`colSpan`/`rowSpan`/`gridAutoFit`/
///   `subgridRows`/`gridAreas`, `gap`/`rowGap`/`colGap`, [#tableLayout(TableLayout)].
/// - Position and size: `relative`, `absolute`, `fixed`, `sticky`, `inset*`, `zIndex`,
///   `inlineSize`/`blockSize` and their `min`/`max` forms, `aspectRatio`, [#objectFit(ObjectFit)],
///   [#objectPosition], [#overflow(Overflow)] (and `overflowX`/`overflowY`),
///   [#container(Container)] and `containerNone`, [#contentVisibilityAuto(CssLength)].
/// - Box: padding `p`/`px`/`py`/`pt`/`pb`/`ps`/`pe`, margin `m`/`mx`/`my`/`mt`/`mb`/`ms`/`me`,
///   `bg`/`background`, [#border(Border)] and its sides (`borderBlockStart`, `borderBlockEnd`,
///   `borderInlineStart`, `borderInlineEnd`), `borderColor`, `rounded`, `shadow`, `outline`,
///   `focusRing`, `opacity`, `accentColor`, [#appearance(Appearance)], [#resize(Resize)].
/// - Text: `textColor`, `fontSize`, `fontFamily`, `fontWeight`, `lineHeight`, `typography`,
///   `writingMode`, `textIndent`, `wordSpacing`, `textAlign`, [#textWrap(TextWrap)], `whiteSpace`,
///   `underline`, `strikethrough`, `highlight`.
/// - Effects: [#transition(Transition, Transition...)] (including [Spring] transitions),
///   [#animation(Animation, Animation...)], `transform`, `translate`, `backdropFilter`,
///   [#cursor(Cursor)].
/// - Conditions: [#on(Condition, StyleBlock)] for states, group states, media features and
///   container queries.
/// - Presets: [#styles(StyleBlock)] runs a shared [StyleBlock] on this target.
/// - Scrolling and anchoring: snapping, scroll margins and markers, `anchorName`, `positionAnchor`,
///   `positionArea`, `positionTryFallbacks`.
///
/// A keyword property with several useful values takes an enum (`cursor(Cursor)`,
/// `overflow(Overflow)`); one with a single useful non-default value has a named toggle
/// (`listStyleNone()`, `tabularNums()`).
///
/// @param <SELF> concrete element or style builder type
public interface Styled<SELF extends Styled<SELF>>
    extends LayoutStyled<SELF>,
        BoxStyled<SELF>,
        TextStyled<SELF>,
        EffectStyled<SELF>,
        ScrollStyled<SELF>,
        SvgStyled<SELF>,
        AnchorStyled<SELF> {

  /// Sets every token of `theme` here so derived values, including spacing, resolve locally.
  /// Descendants inherit the result. The page or live render reports a theme that fails the
  /// contrast check of [Theme#contrastFailures()], at the element or scope that sets it. Derive the
  /// theme from the site's theme to retain its values.
  default SELF theme(Theme theme) {
    return styles(theme::applyTo);
  }

  /// Overrides a single custom property with a value of the token's category. This leaves inherited
  /// aliases computed at their original scope and does not run contrast checks. Use [#theme(Theme)]
  /// for a coordinated change such as a different density or palette.
  default <V extends CssValue> SELF token(DesignToken<V> token, V value) {
    return styles(style -> style.customProperty(CustomProperty.named(token.name()), value));
  }

  /// `color-scheme`, controlling which schemes apply to `light-dark()`, scrollbars, and form
  /// controls on this element and its descendants.
  default SELF colorScheme(ColorScheme scheme) {
    return styles(style -> style.put(CssProperty.COLOR_SCHEME, scheme));
  }

  /// Runs `preset` on this target's declarations, so one [StyleBlock] can be shared by elements,
  /// [ScopeStyle#select(String, StyleBlock)] rules, and state callbacks.
  @Override
  SELF styles(StyleBlock preset);

  /// Sets one CSS declaration from trusted author code, for example `css("text-box-trim",
  /// "trim-both")`. Prefer typed setters first (run `tessera api <query>` to find them, for example
  /// `gridColumns(TrackList...)`, `gridRows(TrackList...)`, `bg(token)`, `shadow(token)`). Pass a
  /// plain property name and a value without a trailing semicolon or `!important`. Never pass user
  /// input. Known properties share the typed setters' precedence. Other names are emitted after
  /// them in the order of their last write.
  default SELF css(String property, String value) {
    return styles(style -> style.authored(property, value));
  }

  /// Style the host's `::before`. Set [#content] to generate the box. Repeated calls extend the
  /// same rule. Apply states to the host first, as in `on(State.HOVER, h -> h.before(...))`. A
  /// generated box can contain queries but cannot nest another selector. Images have no generated
  /// boxes, so the compiler reports `image-generated-box` for an `<img>`.
  default SELF before(StyleBlock styles) {
    return on(Declarations.Generated.BEFORE, styles);
  }

  /// Style the host's `::after`. The same rules apply as for [#before].
  default SELF after(StyleBlock styles) {
    return on(Declarations.Generated.AFTER, styles);
  }

  /// Runs `styles` on declarations that apply only while `condition` holds: a [State] such as
  /// [State#HOVER] (a nested `&:hover:not(:where(:disabled,[aria-disabled="true" i]))` rule), a
  /// state of an enclosing [Group] such as `row.state(State.HOVER)`, a [Media] feature such as
  /// [Media#MOTION_SAFE], or a query of a [Container]. Calling again with an equal condition
  /// extends the same rules, except for a container query with another one written in between.
  /// `styles` may call `on` again to nest conditions.
  ///
  /// Conditional rules nest in the rule of the style they are written on, after its plain
  /// declarations, in a fixed order whatever the call order: container queries, states in [State]
  /// order, group states in the same order, media features, then the starting style. So `ACTIVE`
  /// beats `HOVER`, and a state, which adds the specificity of its pseudo-class, beats every
  /// container query, group state and media feature. Two container queries that hold at once apply
  /// in the order they were written, including after [#responsive].
  default SELF on(Condition condition, StyleBlock styles) {
    return styles(own -> styles.configure(own.nested(condition)));
  }

  /// Selects a reusable block for each registered mode, from narrowest to widest. Pass a method
  /// reference such as `recipe::forSize` or a function returning a block.
  default <M extends Enum<M>> SELF responsive(
      Breakpoints<M> sizes, Function<M, ? extends StyleBlock> preset) {
    return responsive(sizes, (mode, view) -> view.styles(preset.apply(mode)));
  }

  /// Applies the callback once per registered mode, from narrowest to widest, when authoring CSS.
  /// Each block uses the exclusive query from [Breakpoints#only].
  default <M extends Enum<M>> SELF responsive(
      Breakpoints<M> sizes, BiConsumer<M, Declarations> rules) {
    sizes.forEachRange((mode, query) -> on(query, nested -> rules.accept(mode, nested)));
    return self();
  }

  /// Keeps content in the accessibility tree while removing it from the visual layout.
  default SELF visuallyHidden() {
    return absolute()
        .inlineSize(CssLength.px(1))
        .blockSize(CssLength.px(1))
        .p(CssLength.zero())
        .m(CssLength.px(-1))
        .overflow(Overflow.HIDDEN)
        .whiteSpace(WhiteSpace.NOWRAP)
        .border(Border.none());
  }
}
