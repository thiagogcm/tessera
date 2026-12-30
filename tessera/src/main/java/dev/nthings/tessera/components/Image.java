package dev.nthings.tessera.components;

import dev.nthings.tessera.core.ElementBlock;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;

/// Image with an accessible description and reserved layout space. Create one with [#of(String,
/// String)]; it decodes asynchronously and loads lazily (`loading="lazy"`). For a page's hero image
/// with eager loading and head preload, wrap it with `HeroImage.of(image)` in
/// `dev.nthings.tessera.document.components`. Style the `<img>` directly or with
/// [#styles(StyleBlock)]. Set ARIA states, a ref or a transition key with [#element(ElementBlock)].
///
/// - Set [#dimensions(int, int)], a CSS aspect ratio, or [#unknownDimensions()], or the compiler
///   reports `image-dimensions`.
/// - Missing alt text reports `image-alt`. Empty alt marks the image decorative and also needs
///   `role="presentation"` or `aria-hidden="true"`, or the compiler reports `decorative-image`.
public final class Image extends BuiltinComponent
    implements Styled<Image>, TagHost, FluentBuilder<Image> {

  private final TagElement img;

  private Image(String src, String alt) {
    if (src.isBlank()) {
      throw new IllegalArgumentException("Image src cannot be blank");
    }
    this.img = Elements.el(HtmlTag.IMG).attr("src", src).attr("alt", alt);
  }

  /// Creates an image of `src` described by `alt`. Throws IllegalArgumentException if `src` is
  /// blank.
  public static Image of(String src, String alt) {
    return new Image(src, alt);
  }

  @Override
  public Image self() {
    return this;
  }

  /// Applies declarations to the same `<img>` as [#element(ElementBlock)], in call order.
  @Override
  public Image styles(StyleBlock block) {
    img.styles(block);
    return this;
  }

  /// Replaces the resolution candidates for this image, retaining its fallback source. Density
  /// candidates clear any previous `sizes` attribute.
  public Image sources(ImageSources sources) {
    sources.apply(img);
    return this;
  }

  /// Sets the `width` and `height` attributes, which reserve the image's layout space. Throws
  /// IllegalArgumentException if either is not positive.
  public Image dimensions(int width, int height) {
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException("Image width and height must be positive");
    }
    img.dimensions(width, height);
    return this;
  }

  /// Opts out of the `image-dimensions` check when the image's intrinsic dimensions are unknown at
  /// authoring time, such as for external or user-supplied URLs. Prefer [#dimensions(int, int)] or
  /// a CSS `aspect-ratio` whenever the dimensions or ratio are known, to prevent layout shift.
  public Image unknownDimensions() {
    img.unknownDimensions();
    return this;
  }

  /// Runs `block` on the `<img>` now, to set its styles, ARIA states, attributes, refs or
  /// transition key. The image sets `loading` and `decoding` when it renders, unless `block` gave
  /// them a value.
  public Image element(ElementBlock block) {
    block.configure(img);
    return this;
  }

  /// A copy of the configured `<img>` with its loading attributes.
  @Override
  public TagElement toTagElement() {
    var element = img.toTagElement();
    var attributes = AuthoringAccess.get().tag(element).attributes;
    attributes.putIfAbsent("loading", "lazy");
    attributes.putIfAbsent("decoding", "async");
    return element;
  }

  @Override
  IntoElement expand(ViewContext context) {
    return toTagElement();
  }
}
