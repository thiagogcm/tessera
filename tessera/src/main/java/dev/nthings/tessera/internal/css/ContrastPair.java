package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Tokens;
import java.util.ArrayList;
import java.util.List;

/// A text color drawn on a surface, which the contrast check of a theme measures. `use` names what
/// draws it, in the words of a diagnostic.
public record ContrastPair(Ink ink, Surface surface, String use) {

  /// A text color. An author fixes a token by overriding it; any other color is a constant of what
  /// draws it, such as a solid fill's label color.
  public record Ink(CssColor color, String label) {
    public static Ink of(DesignToken.Color token) {
      return new Ink(token, "--" + token.name());
    }
  }

  /// The layers beneath the text, painted upward from the page canvas. An author fixes a surface
  /// whose top layer is a token by overriding it; the fix of a tint is its text color.
  public record Surface(List<CssColor> layers, String label) {

    /// An opaque surface token over the page canvas.
    public static Surface of(DesignToken.Color token) {
      var canvas = new Surface(List.of(Tokens.SURFACE_CANVAS), "--" + Tokens.SURFACE_CANVAS.name());
      return token.equals(Tokens.SURFACE_CANVAS)
          ? canvas
          : canvas.under(token, "--" + token.name());
    }

    /// This surface with `layer` painted over it, described as `label`.
    public Surface under(CssColor layer, String label) {
      var painted = new ArrayList<>(layers);
      painted.add(layer);
      return new Surface(List.copyOf(painted), label);
    }
  }
}
