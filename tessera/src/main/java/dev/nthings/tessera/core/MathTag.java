package dev.nthings.tessera.core;

/// MathML element names for formulas, created with [Elements#el(TagName)]. Their namespace is
/// MathML: start a formula with [#MATH], which may stand wherever text may, and nest the others
/// inside it. Set `display="block"` on the root of a formula that stands on a line of its own, and
/// put it alone in a `div` or `p`, which scrolls in long text when the formula is wider.
///
/// The set is that of MathML Core, which Chromium and Firefox render without a script or a font of
/// the page.
public enum MathTag implements TagName {
  MATH("math"),
  /// An identifier, such as a variable or the name of a function.
  MI("mi"),
  /// A number.
  MN("mn"),
  /// An operator, a fence or a separator.
  MO("mo"),
  /// Text, which may contain HTML elements such as links.
  MTEXT("mtext"),
  /// A string literal.
  MS("ms"),
  MSPACE("mspace"),
  /// A group that counts as one child, such as the whole numerator of a fraction.
  MROW("mrow"),
  /// A fraction: the numerator, then the denominator.
  MFRAC("mfrac"),
  MSQRT("msqrt"),
  /// A root: the radicand, then the index.
  MROOT("mroot"),
  MSTYLE("mstyle"),
  MERROR("merror"),
  MPADDED("mpadded"),
  MPHANTOM("mphantom"),
  MSUB("msub"),
  MSUP("msup"),
  /// A base, then its subscript and its superscript.
  MSUBSUP("msubsup"),
  MUNDER("munder"),
  MOVER("mover"),
  /// A base, then what stands under and over it, such as the limits of a sum.
  MUNDEROVER("munderover"),
  MMULTISCRIPTS("mmultiscripts"),
  MPRESCRIPTS("mprescripts"),
  MTABLE("mtable"),
  MTR("mtr"),
  MTD("mtd"),
  /// A formula, then annotations of it.
  SEMANTICS("semantics"),
  /// The source of a formula in another notation, such as TeX, which browsers do not show.
  ANNOTATION("annotation");

  private final String tagName;

  MathTag(String tagName) {
    this.tagName = tagName;
  }

  @Override
  public String tagName() {
    return tagName;
  }

  /// MathML elements have an end tag in HTML output, so none is void.
  @Override
  public boolean isVoid() {
    return false;
  }

  @Override
  public Namespace namespace() {
    return Namespace.MATHML;
  }

  /// HTML for the elements that hold text, where the HTML parser leaves MathML.
  @Override
  public Namespace contentNamespace() {
    return switch (this) {
      case MI, MN, MO, MTEXT, MS -> Namespace.HTML;
      default -> Namespace.MATHML;
    };
  }
}
