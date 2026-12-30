package dev.nthings.tessera.diagnostic;

/// Content rules that a project can explicitly report as warnings for one imported origin. Every
/// rule is an error by default.
public enum EditorialRule {
  /// A heading skips a level in the page outline.
  HEADING_LEVEL_SKIP("heading-level-skip");

  private final String code;

  EditorialRule(String code) {
    this.code = code;
  }

  /// The stable code used in [Diagnostic#rule()].
  public String code() {
    return code;
  }
}
