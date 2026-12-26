package dev.nthings.site.diagram;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Objects;
import java.util.stream.Stream;

/// Measures text in the site's font, so that boxes fit their labels without a browser. The widths
/// were read from the font at the weight diagrams use.
final class Lettering {
  /// Font size of labels, in pixels.
  static final int SIZE = 14;

  static final int LINE = 19;

  /// Advance widths of the characters from space to `~`, in thousandths of the font size.
  private static final int[] WIDTHS = widths();

  private Lettering() {}

  private static int[] widths() {
    try (var file =
        Objects.requireNonNull(
            Lettering.class.getResourceAsStream("/dev/nthings/site/fonts/archivo-widths.txt"))) {
      return Stream.of(new String(file.readAllBytes(), StandardCharsets.UTF_8).strip().split(" "))
          .mapToInt(Integer::parseInt)
          .toArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static double width(String text) {
    var units = text.chars().map(c -> c >= 32 && c < 127 ? WIDTHS[c - 32] : 700).sum();
    return units * SIZE / 1000.0;
  }

  static double width(Collection<String> lines) {
    return lines.stream().mapToDouble(Lettering::width).max().orElse(0);
  }
}
