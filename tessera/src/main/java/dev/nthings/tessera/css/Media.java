package dev.nthings.tessera.css;

/// A media feature for [Styled#on(Condition, StyleBlock)] and [ScopeStyle#on(Condition.Query,
/// ScopeBlock)], emitted as an `@media` rule.
public enum Media implements Condition.Query {
  /// `prefers-reduced-motion: no-preference`: the user has not asked for less motion. Put movement
  /// here and keep the visible end state outside, so the element is in place without the motion.
  MOTION_SAFE("(prefers-reduced-motion: no-preference)"),
  /// `forced-colors: active`: the browser replaces colors with the user's palette, such as Windows
  /// contrast themes. Backgrounds become the canvas color and background images disappear, so put
  /// state shown only through them here, drawn with borders, outlines or native rendering.
  FORCED_COLORS("(forced-colors: active)"),
  /// `print`: the page is laid out on paper or exported to PDF, where nobody can scroll. Show here
  /// what a scroll container would cut off.
  PRINT("print");

  private final String query;
  private final String prelude;

  Media(String query) {
    this.query = query;
    this.prelude = "@media " + query;
  }

  /// The browser query passed to `matchMedia`, without the CSS `@media` prefix.
  public String query() {
    return query;
  }

  /// The `@media` prelude that opens the nested rule.
  String prelude() {
    return prelude;
  }
}
