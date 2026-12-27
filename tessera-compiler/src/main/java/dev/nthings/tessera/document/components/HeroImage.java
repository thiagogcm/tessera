package dev.nthings.tessera.document.components;

import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.ViewKey;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.document.DocumentNode;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Document decorator that places a portable [Image] as the page's main above-the-fold hero image:
/// it loads eagerly with `fetchpriority="high"` and contributes a `<link rel="preload">` to
/// `<head>`. Preloading is a document operation, so the result is [DocumentContent]. A page allows
/// one hero image; a second reports `duplicate-hero-image`.
public final class HeroImage {

  private static final class HeroSlot {
    private @Nullable String src;
  }

  private static final ViewKey<HeroSlot> HERO =
      ViewKey.of("hero-image", HeroSlot.class, HeroSlot::new);

  private HeroImage() {}

  /// Places `image` as the page's hero image. Configure `image` (dimensions, element styles, ARIA)
  /// before expanding the page.
  public static DocumentContent of(Image image) {
    return DocumentNode.component(HeroImage.class, context -> expand(image, context));
  }

  private static DocumentContent expand(Image image, DocumentContext context) {
    var hero = image.toTagElement().removeAttr("loading");
    var attributes = AuthoringAccess.tag(hero).attributes;
    attributes.putIfAbsent("fetchpriority", "high");
    var src = Objects.requireNonNull(attributes.get("src"));
    var slot = context.state(HERO);
    var first = slot.src;
    if (first != null) {
      context.report(
          "duplicate-hero-image",
          "Only one hero image is allowed per page: '"
              + first
              + "' is already the hero, so '"
              + src
              + "' cannot be",
          "Place one hero image per page; load the others lazily.");
      return hero;
    }
    slot.src = src;
    var preload = Elements.link().attr("rel", "preload").attr("as", "image").attr("href", src);
    for (var name : List.of("fetchpriority", "crossorigin", "referrerpolicy")) {
      var value = attributes.get(name);
      if (value != null) {
        preload.attr(name, value);
      }
    }
    var candidates = attributes.get("srcset");
    if (candidates != null) {
      preload.attr("imagesrcset", candidates);
      var sizes = attributes.get("sizes");
      if (sizes != null) {
        preload.attr("imagesizes", sizes);
      }
    }
    context.contributeHead(preload);
    return hero;
  }
}
