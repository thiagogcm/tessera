package dev.nthings.tessera.astrohomepage;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/// Shared homepage fragments: images, CTAs, and the install chip.
final class Ui {
  private static final String INSTALL_COMMAND = "npm create astro@latest";
  private static final Pattern VIEW_BOX =
      Pattern.compile("viewBox=\"\\s*[-0-9.]+\\s+[-0-9.]+\\s+([0-9.]+)\\s+([0-9.]+)\"");
  private static final Pattern WIDTH = Pattern.compile("\\bwidth=\"([0-9.]+)");
  private static final Pattern HEIGHT = Pattern.compile("\\bheight=\"([0-9.]+)");

  private final Path resources;

  Ui(Path resources) {
    this.resources = resources;
  }

  Image img(String src, String alt, int width, int height) {
    return Image.of(src, alt).dimensions(width, height);
  }

  Image decorative(String src, int width, int height) {
    return Image.of(src, "").dimensions(width, height).element(el -> el.ariaHidden(true));
  }

  Image svg(String published, String relative, String alt) {
    var size = svgSize(resources.resolve(relative));
    return Image.of(published, alt).dimensions(size[0], size[1]);
  }

  Image svgDecorative(String published, String relative) {
    var size = svgSize(resources.resolve(relative));
    return Image.of(published, "").dimensions(size[0], size[1]).element(el -> el.ariaHidden(true));
  }

  TagElement primaryCta(String href, String label) {
    return a(href).attr("class", "btn-primary").child(span().text(label));
  }

  TagElement secondaryCta(String href, String label) {
    return a(href).attr("class", "btn-secondary").text(label);
  }

  TagElement installChip() {
    return div()
        .attr("class", "install-chip")
        .children(
            Icon.stroked(14, Icon.path("M8 4l8 8-8 8")),
            code().text(INSTALL_COMMAND),
            div()
                .attr("class", "copy-wrap")
                .children(
                    button()
                        .attr("type", "button")
                        .attr("class", "copy-btn")
                        .attr("data-copy", INSTALL_COMMAND)
                        .attr("title", "Copy to clipboard")
                        .ariaLabel("Copy to clipboard")
                        .inlineFlex().itemsCenter().justifyCenter()
                        .inlineSize(CssLength.rem(1.5)).blockSize(CssLength.rem(1.5))
                        .child(Icon.stroked(20, Icon.path("M4 4h11v3M4 4v12h3M9 9h11v12H9Z"))),
                    p().attr("class", "copy-tip")
                        .attr("data-copied", "")
                        .attr("data-visible", "false")
                        .role(dev.nthings.tessera.core.Role.STATUS)));
  }

  static int[] svgSize(Path file) {
    try {
      var text = Files.readString(file);
      var box = VIEW_BOX.matcher(text);
      if (box.find()) {
        var widthGroup = box.group(1);
        var heightGroup = box.group(2);
        if (widthGroup != null && heightGroup != null) {
          var width = Math.max(1, Math.round(Float.parseFloat(widthGroup)));
          var height = Math.max(1, Math.round(Float.parseFloat(heightGroup)));
          return new int[] {width, height};
        }
      }
      var w = WIDTH.matcher(text);
      var h = HEIGHT.matcher(text);
      if (w.find() && h.find()) {
        var widthGroup = w.group(1);
        var heightGroup = h.group(1);
        if (widthGroup != null && heightGroup != null) {
          return new int[] {
            Math.max(1, Math.round(Float.parseFloat(widthGroup))),
            Math.max(1, Math.round(Float.parseFloat(heightGroup)))
          };
        }
      }
      return new int[] {24, 24};
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
