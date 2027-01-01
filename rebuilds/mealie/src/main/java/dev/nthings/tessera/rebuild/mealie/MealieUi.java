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
        .inlineSize(CssLength.px(size)).blockSize(CssLength.px(size))
        .toTagElement();
  }

  static TagElement gitMark(CssColor color) {
    return Icon.svg(448, 512)
        .dimensions(20, 22)
        .fill(color)
        .child(
            Icon.path(
                "M439.6 236.1 244 40.5c-5.4-5.5-12.8-8.5-20.4-8.5s-15 3-20.4 8.4L162.5 81l51.5"
                    + " 51.5c27.1-9.1 52.7 16.8 43.4 43.7l49.7 49.7c34.2-11.8 61.2 31 35.5"
                    + " 56.7-26.5 26.5-70.2-2.9-56-37.3L240.3 199v121.9c25.3 12.5 22.3 41.8 9.1"
                    + " 55-6.4 6.4-15.2 10.1-24.3 10.1s-17.8-3.6-24.3-10.1c-17.6-17.6-11.1-46.9"
                    + " 11.2-56v-123c-20.8-8.5-24.6-30.7-18.6-45L142.6 101 8.5 235.1C3 240.6 0"
                    + " 247.9 0 255.5s3 15 8.5 20.4l195.6 195.7c5.4 5.4 12.7 8.4 20.4 8.4s15-3"
                    + " 20.4-8.4l194.7-194.7c5.4-5.4 8.4-12.8 8.4-20.4s-3-15-8.4-20.4"));
  }

  static TagElement versionIcon() {
    return Icon.stroked(
        12,
        Icon.path(
            "M12.586 2.586A2 2 0 0 0 11.172 2H4a2 2 0 0 0-2 2v7.172a2 2 0 0 0 .586 1.414l8.704"
                + " 8.704a2.426 2.426 0 0 0 3.42 0l6.58-6.58a2.426 2.426 0 0 0 0-3.42z"),
        Icon.circle(7.5, 7.5, 0.5));
  }

  static TagElement starsIcon() {
    return Icon.stroked(
        12,
        Icon.path(
            "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.12 2.12 0 0 0 1.595 1.16l5.166.756a.53.53"
                + " 0 0 1 .294.904l-3.736 3.638a2.12 2.12 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56"
                + "l-4.618-2.428a2.12 2.12 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.12"
                + " 2.12 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.12 2.12 0 0 0"
                + " 1.597-1.16z"));
  }

  static TagElement forksIcon() {
    return Icon.stroked(
        12,
        Icon.circle(12, 18, 3),
        Icon.circle(6, 6, 3),
        Icon.circle(18, 6, 3),
        Icon.path("M18 9v2c0 .6-.4 1-1 1H7c-.6 0-1-.4-1-1V9"),
        Icon.path("M12 12v3"));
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
        .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), s -> s.underline());
  }

  static CssColor canvas() {
    return CssColor.lightDark(MealieTheme.CANVAS_LIGHT, MealieTheme.CANVAS_DARK);
  }
}
