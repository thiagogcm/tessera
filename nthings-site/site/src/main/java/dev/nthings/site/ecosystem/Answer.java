package dev.nthings.site.ecosystem;

import java.util.function.Function;

/// What one participant answers to another.
sealed interface Answer<T> {
  record Given<T>(T value) implements Answer<T> {}

  /// `error` is a code from the specifications, such as `invalid_grant`.
  record Refused<T>(String error) implements Answer<T> {}

  static <T> Answer<T> given(T value) {
    return new Given<>(value);
  }

  static <T> Answer<T> refused(String error) {
    return new Refused<>(error);
  }

  default boolean isRefused() {
    return this instanceof Refused;
  }

  default T value() {
    return switch (this) {
      case Given<T>(var value) -> value;
      case Refused<T>(var error) -> throw new IllegalStateException("Refused: " + error);
    };
  }

  default String text(Function<T, String> words) {
    return switch (this) {
      case Given<T>(var value) -> words.apply(value);
      case Refused<T>(var error) -> "Refused: " + error;
    };
  }
}
