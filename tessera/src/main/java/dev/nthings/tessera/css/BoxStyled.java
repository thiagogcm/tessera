package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

import dev.nthings.tessera.internal.foundation.Decimals;

/// Spacing, background, borders, shadows, outlines, and form-control presentation. Part of
/// [Styled].
///
/// @param <SELF> concrete element or style builder type
interface BoxStyled<SELF extends BoxStyled<SELF>> extends StyleTarget<SELF> {

  /// Padding on all sides: [#px(CssLength)] and [#py(CssLength)].
  default SELF p(CssLength length) {
    return px(length).py(length);
  }

  /// `padding-inline`. Removes [#ps(CssLength)] and [#pe(CssLength)].
  default SELF px(CssLength length) {
    return put(this, CssProperty.PADDING_INLINE, length);
  }

  /// `padding-block`. Removes [#pt(CssLength)] and [#pb(CssLength)].
  default SELF py(CssLength length) {
    return put(this, CssProperty.PADDING_BLOCK, length);
  }

  /// `padding-block-start`.
  default SELF pt(CssLength length) {
    return put(this, CssProperty.PADDING_BLOCK_START, length);
  }

  /// `padding-block-end`.
  default SELF pb(CssLength length) {
    return put(this, CssProperty.PADDING_BLOCK_END, length);
  }

  /// `padding-inline-start`.
  default SELF ps(CssLength length) {
    return put(this, CssProperty.PADDING_INLINE_START, length);
  }

  /// `padding-inline-end`.
  default SELF pe(CssLength length) {
    return put(this, CssProperty.PADDING_INLINE_END, length);
  }

  /// Margin on all sides: [#mx(CssLength)] and [#my(CssLength)].
  default SELF m(CssLength length) {
    return mx(length).my(length);
  }

  /// `margin-inline`. Removes [#ms(CssLength)] and [#me(CssLength)].
  default SELF mx(CssLength length) {
    return put(this, CssProperty.MARGIN_INLINE, length);
  }

  /// `margin-block`. Removes [#mt(CssLength)] and [#mb(CssLength)].
  default SELF my(CssLength length) {
    return put(this, CssProperty.MARGIN_BLOCK, length);
  }

  /// `margin-block-start`.
  default SELF mt(CssLength length) {
    return put(this, CssProperty.MARGIN_BLOCK_START, length);
  }

  /// `margin-block-end`.
  default SELF mb(CssLength length) {
    return put(this, CssProperty.MARGIN_BLOCK_END, length);
  }

  /// `margin-inline-start`.
  default SELF ms(CssLength length) {
    return put(this, CssProperty.MARGIN_INLINE_START, length);
  }

  /// `margin-inline-end`.
  default SELF me(CssLength length) {
    return put(this, CssProperty.MARGIN_INLINE_END, length);
  }

  /// `background` set to a single color.
  default SELF bg(CssColor color) {
    return put(this, CssProperty.BACKGROUND, color);
  }

  /// Replaces the entire background, including prior image and size declarations.
  default SELF background(Background background) {
    return put(this, CssProperty.BACKGROUND, background);
  }

  /// A stack of masks, first on top. Transparent areas hide the element and its content. A new mask
  /// resets [#maskComposite]. Masking does not change hit testing.
  default SELF mask(ImageLayer first, ImageLayer... rest) {
    return put(this, CssProperty.MASK, first, rest);
  }

  /// Combine each mask with those below it. CSS repeats a short list of operations.
  default SELF maskComposite(MaskComposite first, MaskComposite... rest) {
    return put(this, CssProperty.MASK_COMPOSITE, first, rest);
  }

  /// Clear masking, for example when switching to forced colors.
  default SELF noMask() {
    return put(this, CssProperty.MASK, "none");
  }

  /// Sets the border on all four sides; [Border#none()] removes it and [Border#hairline(CssColor)]
  /// is the usual 1px divider. Removes [#borderColor(CssColor)] and the side borders.
  default SELF border(Border border) {
    return put(this, CssProperty.BORDER, border);
  }

  /// `border-block-start`.
  default SELF borderBlockStart(Border border) {
    return put(this, CssProperty.BORDER_BLOCK_START, border);
  }

  /// `border-block-end`.
  default SELF borderBlockEnd(Border border) {
    return put(this, CssProperty.BORDER_BLOCK_END, border);
  }

  /// `border-inline-start`.
  default SELF borderInlineStart(Border border) {
    return put(this, CssProperty.BORDER_INLINE_START, border);
  }

  /// `border-inline-end`.
  default SELF borderInlineEnd(Border border) {
    return put(this, CssProperty.BORDER_INLINE_END, border);
  }

  /// `border-color` on all four sides. A side border keeps its own color whatever the call order.
  default SELF borderColor(CssColor color) {
    return put(this, CssProperty.BORDER_COLOR, color);
  }

  /// Sets `border-collapse: separate` with zero `border-spacing`, for gapless table borders.
  default SELF borderSeparateZero() {
    return styles(style ->
        style
            .put(CssProperty.BORDER_COLLAPSE, "separate")
            .put(CssProperty.BORDER_SPACING, CssLength.zero()));
  }

  /// `border-radius` on all corners.
  default SELF rounded(CssLength radius) {
    return put(this, CssProperty.BORDER_RADIUS, radius);
  }

  /// A `box-shadow` value: one [Shadow] layer, [CssShadow#of(Shadow, Shadow...)],
  /// [CssShadow#none()], or a [DesignToken.Shadow].
  default SELF shadow(CssShadow shadow) {
    return put(this, CssProperty.BOX_SHADOW, shadow);
  }

  /// Two or more box shadow layers, first on top.
  default SELF shadow(Shadow first, Shadow second, Shadow... rest) {
    var layers = new Shadow[rest.length + 1];
    layers[0] = second;
    System.arraycopy(rest, 0, layers, 1, rest.length);
    return put(this, CssProperty.BOX_SHADOW, CssShadow.of(first, layers));
  }

  /// `outline`; [Border#none()] removes it.
  default SELF outline(Border outline) {
    return put(this, CssProperty.OUTLINE, outline);
  }

  /// `outline-offset`, the gap between the border edge and the outline.
  default SELF outlineOffset(CssLength offset) {
    return put(this, CssProperty.OUTLINE_OFFSET, offset);
  }

  /// A 2px outline in `accent`, offset 2px from the border edge.
  default SELF focusRing(CssColor accent) {
    return outline(Border.solid(CssLength.px(2), accent)).outlineOffset(CssLength.px(2));
  }

  /// `opacity`, from 0 (transparent) to 1 (opaque).
  default SELF opacity(double value) {
    return put(this, CssProperty.OPACITY, Decimals.format(value));
  }

  /// `accent-color`, the tint of checkboxes, radios, range inputs and progress bars.
  default SELF accentColor(CssColor color) {
    return put(this, CssProperty.ACCENT_COLOR, color);
  }

  /// `appearance`: [Appearance#NONE] drops native control rendering, and [Appearance#BASE_SELECT]
  /// opts a `<select>` into the stylable base rendering.
  default SELF appearance(Appearance appearance) {
    return put(this, CssProperty.APPEARANCE, appearance);
  }

  /// `resize`: which axes the user can drag to resize the element, such as a `<textarea>`.
  default SELF resize(Resize axes) {
    return put(this, CssProperty.RESIZE, axes);
  }

  /// Emits `field-sizing: content`: form controls grow with their content.
  default SELF fieldSizingContent() {
    return put(this, CssProperty.FIELD_SIZING, "content");
  }

  /// `background-image` layers, first on top, over the [#bg(CssColor)] color. Setting the
  /// background again removes them, so write the color first.
  default SELF backgroundImage(CssImage first, CssImage... rest) {
    return put(this, CssProperty.BACKGROUND_IMAGE, first, rest);
  }

  /// `background-size`, the size of one tile of every background image.
  default SELF backgroundSize(CssLength inline, CssLength block) {
    return put(this, CssProperty.BACKGROUND_SIZE, inline.toCss() + " " + block.toCss());
  }

  /// `clip-path`: the element is visible, and can be pressed, only inside `shape`. Its borders,
  /// shadow and outline are cut too, so keep focus styles inside the shape.
  default SELF clipPath(CssShape shape) {
    return put(this, CssProperty.CLIP_PATH, shape);
  }
}
