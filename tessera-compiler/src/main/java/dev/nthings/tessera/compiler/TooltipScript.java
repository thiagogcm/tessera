package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.PageScript;

/// The page script that shows the tooltips of a document's elements.
final class TooltipScript {

  static final PageScript INSTANCE =
      PageScript.fromResource("tessera-tooltip", TooltipScript.class, "tessera-tooltip.js");

  private TooltipScript() {}
}
