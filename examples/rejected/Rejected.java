package example;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.document.components.TableOfContents;

class Rejected {
  void wrongParent() {
    div().child(TableOfContents.of("Contents")); // reject TableOfContents IntoElement
  }

  void wrongOwner() {
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(CodeBlock.LINE, t -> t.fontWeight(700))); // reject CodeBlock ContentTabs
  }
}
