package example;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ComponentPart;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.document.components.TableOfContents;

class Rejected {
  void liveActionOnPortableButton() {
    Button.of("Save").onClick(() -> {}); // reject Button onClick
  }

  void wrongParent() {
    div().child(TableOfContents.of("Contents")); // reject TableOfContents IntoElement
  }

  void externalPartOnTabs() {
    var title = ComponentPart.of(Rejected.class, ":scope h2");
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(title, t -> t.fontWeight(700))); // reject example.Rejected ContentTabs
  }

  void breadcrumbInOutline() {
    TableOfContents.of("Contents")
        .scopeStyles(s -> s.part(Breadcrumbs.LINK, t -> t.underline())); // reject Breadcrumbs TableOfContents
  }

  void wrongResultOwner() {
    SearchPalette.of()
        .scopeStyles(s -> s.part(ContentTabs.TAB, t -> t.underline())); // reject ContentTabs SearchPalette
  }

  void wrongOwner() {
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(CodeBlock.LINE, t -> t.fontWeight(700))); // reject CodeBlock ContentTabs
  }
}
