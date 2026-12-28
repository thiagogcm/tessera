package dev.nthings.tessera.document.components;

import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.Picture;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.document.DocumentTree;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Document decorator that places a portable [Image] or [Picture] as the page's main above-the-fold
/// hero image: it loads eagerly with `fetchpriority="high"` and contributes a `<link
/// rel="preload">` to `<head>`. Preloading is a document operation, so the result is
/// [DocumentContent]. A page allows one hero image; a second reports `duplicate-hero-image`.
public final class HeroImage {

  private static final class HeroSlot {
    private @Nullable String src;
  }

  private static final StateKey<HeroSlot> HERO =
      StateKey.of("hero-image", HeroSlot.class, HeroSlot::new);

  private HeroImage() {}

  /// Places `image` as the page's hero image. Configure `image` (dimensions, element styles, ARIA)
  /// before expanding the page.
  public static DocumentContent of(Image image) {
    return DocumentTree.component(
        HeroImage.class, context -> expand(image.toTagElement(), null, context));
  }

  /// Preload one composition per exclusive viewport range, sharing a single hero slot.
  public static DocumentContent of(Picture picture) {
    return DocumentTree.component(
        HeroImage.class,
        context ->
            expand(picture.toTagElement(), WidgetBridge.get().fallbackMedia(picture), context));
  }

  private static DocumentContent expand(
      TagElement root, @Nullable String fallbackMedia, DocumentContext context) {
    // Picture builds only source tags followed by a fresh image. Read the actual rendered
    // candidates here so the preload and picture cannot disagree.
    var children = AuthoringAccess.get().tag(root).children;
    var hero = fallbackMedia == null ? root : (TagElement) children.getLast();
    hero.removeAttr("loading");
    var attributes = AuthoringAccess.get().tag(hero).attributes;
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
      return root;
    }
    slot.src = src;
    if (fallbackMedia != null) {
      for (int i = 0; i < children.size() - 1; i++) {
        var source = AuthoringAccess.get().tag((TagElement) children.get(i)).attributes;
        context.contributeHead(
            preload(attributes, source).attr("media", Objects.requireNonNull(source.get("media"))));
      }
    }
    var link = preload(attributes, attributes).attr("href", src);
    if (fallbackMedia != null) {
      link.attr("media", fallbackMedia);
    }
    context.contributeHead(link);
    return root;
  }

  private static TagElement preload(Map<String, String> attributes, Map<String, String> files) {
    var preload = Elements.link().attr("rel", "preload").attr("as", "image");
    for (var name : List.of("fetchpriority", "crossorigin", "referrerpolicy")) {
      var value = attributes.get(name);
      if (value != null) {
        preload.attr(name, value);
      }
    }
    var candidates = files.get("srcset");
    if (candidates != null) {
      preload.attr("imagesrcset", candidates);
      var sizes = files.get("sizes");
      if (sizes != null) {
        preload.attr("imagesizes", sizes);
      }
    }
    return preload;
  }
}
