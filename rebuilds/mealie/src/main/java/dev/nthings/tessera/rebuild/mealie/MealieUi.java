package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;

/// Shared links, decorative images, and icon buttons for the Mealie chrome.
final class MealieUi {
  private MealieUi() {}

  static TagElement external(String href, String text) {
    return a(href, text).attr("target", "_blank").attr("rel", "noopener");
  }

  static Image decorative(String src, int width, int height) {
    return Image.of(src, "")
        .dimensions(width, height)
        .element(img -> img.ariaHidden(true).role(Role.PRESENTATION));
  }

  static TagElement brandIcon(String src, int size) {
    return decorative(src, size, size)
        .element(img -> img.inlineSize(CssLength.px(size)).blockSize(CssLength.px(size)))
        .toTagElement();
  }

  static TagElement logo() {
    return logo(MealieTheme.WHITE);
  }

  static TagElement logo(CssColor color) {
    return Icon.svg(24, 24)
        .dimensions(24, 24)
        .fill(color)
        .child(
            Icon.path(
                "M8.1 13.34 3.91 9.16a4.01 4.01 0 0 1 0-5.66l7.02 7zm5.31-.34 6.88 6.88-1.41"
                    + " 1.41L12 14.41l-6.88 6.88-1.41-1.41 9.65-9.66-.2-.22a1.98 1.98 0 0 1"
                    + " 0-2.81l4.34-4.37.93.92L15.19 7l.96.94 3.24-3.25.92.92-3.25 3.24.94.96"
                    + " 3.26-3.25.92.94-4.37 4.34c-.78.78-2.04.78-2.81 0l-.22-.2z"));
  }

  static TagElement menuIcon() {
    return Icon.stroked(
        24, Icon.path("M4 5h16"), Icon.path("M4 12h16"), Icon.path("M4 19h16"));
  }

  static TagElement closeIcon() {
    return Icon.stroked(24, Icon.path("M6 6l12 12"), Icon.path("M18 6L6 18"));
  }

  static TagElement muted(String text) {
    return span().textColor(Tokens.TEXT_MUTED).text(text);
  }

  static TagElement orangeLink(String href, String text) {
    return a(href, text)
        .textColor(MealieTheme.ORANGE)
        .fontWeight(600)
        .textDecorationNone()
        .on(State.HOVER, s -> s.underline());
  }

  static CssColor canvas() {
    return CssColor.lightDark(MealieTheme.CANVAS_LIGHT, MealieTheme.CANVAS_DARK);
  }
}
