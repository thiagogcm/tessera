package dev.nthings.tessera.css;

/// A CSS counter: reset it with [Styled#counterReset(Counter)], step it with
/// [Styled#counterIncrement(Counter)], and print it with [CssContent#counter(Counter)]. The
/// constructor throws IllegalArgumentException if `name` is not a CSS identifier, starts with `--`,
/// or is `none`, `default` or a CSS-wide keyword.
public record Counter(String name) implements CssValue {

  public Counter {
    CssIdent.requirePlain(name);
  }

  /// The counter `name`, such as `step`.
  public static Counter named(String name) {
    return new Counter(name);
  }

  @Override
  public String toCss() {
    return name;
  }
}
