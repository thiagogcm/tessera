package dev.nthings.tessera.css;

/// A CSS anchor name for anchor positioning: [Styled#anchorName(Anchor)] names an element, and
/// [Styled#positionAnchor(Anchor)] places another element against it. Serializes as `--name`. Pass
/// `name` without the leading `--`; the constructor throws IllegalArgumentException if it is empty,
/// starts with `-`, or has characters outside `[A-Za-z0-9_-]`.
public record Anchor(String name) implements CssValue {

  public Anchor {
    CssIdent.requireCustom(name);
  }

  /// The anchor `--name`.
  public static Anchor named(String name) {
    return new Anchor(name);
  }

  @Override
  public String toCss() {
    return "--" + name;
  }
}
