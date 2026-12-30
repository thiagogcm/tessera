package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.el;

import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;

/// Decorative marks next to text or on named controls.
enum Glyph {
  NEXT("M4 12h16m-7-7 7 7-7 7"),
  OPEN("M6 18 18 6M7 6h11v11"),
  SUN(
      "M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0M12 1.5v2m0 17v2M1.5 12h2m17 0h2M4.5 4.5 6 6m12 12 1.5 1.5M4.5 19.5 6 18M18 6l1.5-1.5"),
  MOON("M20.8 14A9 9 0 1 1 10 3.2 8 8 0 0 0 20.8 14Z"),
  PAUSE("M8.5 6v12m7-12v12"),
  PLAY("M7 4.5 19 12 7 19.5Z"),
  TRACE("M2 12h5l3-9 4.5 18 3-9H22"),
  FILE("M13 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V9l-7-7ZM13 2v7h7M8 13h8m-8 4h5"),
  SEARCH("M17.5 10.5a7 7 0 1 1-14 0 7 7 0 0 1 14 0ZM16 16l5 5"),
  GITHUB(
      "M12 1.2a11 11 0 0 0-3.48 21.44c.55.1.75-.24.75-.53v-2.05c-3.06.66-3.71-1.3-3.71-1.3-.5-1.27-1.22-1.6-1.22-1.6-1-.68.07-.67.07-.67 1.1.08 1.68 1.14 1.68 1.14.98 1.69 2.58 1.2 3.21.92.1-.71.39-1.2.71-1.47-2.44-.28-5.01-1.22-5.01-5.44 0-1.2.43-2.18 1.13-2.95-.11-.28-.5-1.4.11-2.92 0 0 .92-.3 3.02 1.12a10.4 10.4 0 0 1 5.49 0c2.1-1.42 3.02-1.12 3.02-1.12.61 1.52.22 2.64.11 2.92.7.77 1.13 1.75 1.13 2.95 0 4.23-2.57 5.15-5.02 5.43.4.35.75 1.02.75 2.06v2.98c0 .29.2.64.76.53A11 11 0 0 0 12 1.2Z");

  private final String path;

  Glyph(String path) {
    this.path = path;
  }

  TagElement icon() {
    return Svg.drawing(24, 24)
        .ariaHidden(true)
        .child(
            this == GITHUB
                ? el(SvgTag.PATH).attr("d", path).attr("fill", "currentColor")
                : Svg.path(path)
                    .attr("stroke", "currentColor")
                    .attr("stroke-width", this == PAUSE ? "3.5" : "1.8")
                    .attr("stroke-linecap", "round")
                    .attr("stroke-linejoin", "round"));
  }
}
