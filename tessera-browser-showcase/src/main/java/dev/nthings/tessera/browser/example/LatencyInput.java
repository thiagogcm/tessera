package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.small;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.visualization.Bands;
import dev.nthings.tessera.visualization.Distribution;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Recompute the input histogram only on edits. Worker progress can render the same preview again.
record LatencyInput(
    String text, byte[] sample, @Nullable String error, @Nullable TagElement preview) {
  private static final Bands BANDS =
      Bands.splitAt(16, 32, 48, 64, 80, 96, 112, 128, 144, 160, 176, 192, 208, 224, 240);

  static LatencyInput read(String text) {
    var parts = text.strip().split("\\s+", 1025);
    if (parts.length < 2 || parts.length > 1024) {
      return invalid(text, "Enter between 2 and 1024 measurements.");
    }
    var sample = new byte[parts.length];
    var times = new long[parts.length];
    for (var i = 0; i < parts.length; i++) {
      int value;
      try {
        value = Integer.parseInt(parts[i]);
      } catch (NumberFormatException ignored) {
        value = -1;
      }
      if (value < 0 || value > 255) {
        return invalid(text, "Use whole milliseconds from 0 to 255.");
      }
      times[i] = value;
      sample[i] = (byte) value;
    }
    return new LatencyInput(text, sample, null, histogram(Distribution.of(times)));
  }

  private static LatencyInput invalid(String text, String message) {
    return new LatencyInput(text, new byte[0], message, null);
  }

  private static TagElement histogram(Distribution times) {
    var buckets = times.histogram(BANDS);
    var peak = buckets.stream().mapToLong(Distribution.Bucket::count).max().orElseThrow();
    var bars = div().flex().itemsEnd().gap(px(4)).blockSize(px(86)).role(Role.IMG);
    var readings = new StringJoiner(", ");
    for (var bucket : buckets) {
      var count = bucket.count();
      var label = bucket.band().label() + " ms · " + count;
      if (count > 0) {
        readings.add(label);
      }
      bars.child(
          div()
              .title(label)
              .flexGrow(1)
              .minBlockSize(px(2))
              .rounded(Tokens.RADIUS_SM)
              .bg(count > 0 ? Tokens.ACCENT_PRIMARY : Tokens.BORDER_SUBTLE)
              .live(style -> style.blockSize(pct(100.0 * count / peak))));
    }
    var axis = div(small("0 ms"), small("128"), small("255 ms")).flex().justifyBetween();
    // Nearest-rank p50 gives the lower middle reading. For an odd count both ranks coincide.
    int count = Math.toIntExact(times.size());
    long lower = times.percentile(50).orElseThrow();
    long upper = times.quantile(count / 2 + 1, count).orElseThrow();
    double median = (lower + upper) / 2.0;
    return div(
            small(count + " readings · Median " + median + " ms").fontWeight(600),
            bars.ariaLabel("Response time histogram. " + readings),
            axis.textColor(Tokens.TEXT_MUTED))
        .grid()
        .gap(px(6))
        .tabularNums();
  }
}
