package dev.nthings.tessera.css;

/// A custom property local to some elements, such as a per-item index: set it with
/// [Declarations#customProperty(CustomProperty, CssValue)] and read it with
/// [CssNumber#property(CustomProperty)] or [CssContent#property(CustomProperty)]. Theme-wide values
/// belong in a [DesignToken] instead. Serializes as `--name`. Pass `name` without the leading `--`;
/// the constructor throws IllegalArgumentException if it is empty, starts with `-`, or has
/// characters outside `[A-Za-z0-9_-]`.
public record CustomProperty(String name) implements CssValue {

  public CustomProperty {
    CssIdent.requireCustom(name);
  }

  /// The custom property `--name`.
  public static CustomProperty named(String name) {
    return new CustomProperty(name);
  }

  @Override
  public String toCss() {
    return "--" + name;
  }
}
