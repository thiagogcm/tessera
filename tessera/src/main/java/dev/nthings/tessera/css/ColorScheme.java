package dev.nthings.tessera.css;

/// Allowed color schemes for `color-scheme` on a [Theme] ([Theme#withColorScheme(ColorScheme)]) or
/// element ([Styled#colorScheme(ColorScheme)]).
public enum ColorScheme implements CssKeyword {
  /// Supports both light and dark schemes, following the reader's preference or an active
  /// `ColorSchemeToggle`.
  LIGHT_DARK {
    @Override
    public String toCss() {
      return "light dark";
    }
  },
  /// Locks colors, scrollbars, and form controls to the light scheme.
  LIGHT,
  /// Locks colors, scrollbars, and form controls to the dark scheme.
  DARK
}
