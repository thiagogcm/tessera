package dev.nthings.tessera.css;

import java.time.Duration;

/// A CSS time: milliseconds written inline, or a design token. Used by [Transition] and
/// [Animation]. Build values with [#ms(double)] or [#of(Duration)].
public sealed interface CssDuration extends CssValue permits CssText, DesignToken.Duration {

  /// `<millis>ms`, such as `150ms`. Throws IllegalArgumentException if `millis` is negative.
  static CssDuration ms(double millis) {
    if (!(millis >= 0)) {
      throw new IllegalArgumentException("Duration cannot be negative: " + millis);
    }
    return CssText.of(millis, "ms");
  }

  /// Converts a non-negative [Duration] into CSS milliseconds. Throws IllegalArgumentException if
  /// `duration` is negative.
  static CssDuration of(Duration duration) {
    return ms(duration.toNanos() / 1_000_000.0);
  }
}
