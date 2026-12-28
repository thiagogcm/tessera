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
  // try Breadcrumbs.of(home, guide) with at least one link. See just api trail
  void emptyTrail() {
    Breadcrumbs.of(); // reject compiler.err.cant.apply.symbols Breadcrumbs Link
  }

  // try LiveElement.of(button).onClick(handler) for Java events. See just api Button.onClick
  void liveActionOnPortableButton() {
    Button.of("Save").onClick(() -> {}); // reject compiler.err.cant.resolve.location.args Button onClick
  }

  // try DocumentElement.of(div(), outline) for document children. See just api outline
  void wrongParent() {
    div().child(TableOfContents.of("Contents")); // reject compiler.misc.inconvertible.types TableOfContents IntoElement
  }

  // try ContentTabs.TAB.styles(t -> t.underline()) to keep the owner. See just api metric
  void wrongPresetOwner() {
    var line = CodeBlock.LINE.styles(t -> t.underline());
    ContentTabs.of("Format").scopeStyles(line); // reject compiler.misc.inconvertible.types CodeBlock ContentTabs
  }

  // try ContentTabs.SELECTED_TAB inside ContentTabs.scopeStyles. See just api tabs
  void externalPartOnTabs() {
    var title = ComponentPart.of(Rejected.class, ":scope h2");
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(title, t -> t.fontWeight(700))); // reject compiler.misc.inconvertible.types example.Rejected ContentTabs
  }

  // try TableOfContents.LINK inside TableOfContents.scopeStyles. See just api rail
  void breadcrumbInOutline() {
    TableOfContents.of("Contents")
        .scopeStyles(s -> s.part(Breadcrumbs.LINK, t -> t.underline())); // reject compiler.misc.inconvertible.types Breadcrumbs TableOfContents
  }

  // try SearchPalette.INDEXED_RESULT for fetched links or AUTHORED_RESULT for items. See just api metadata
  void wrongResultOwner() {
    SearchPalette.of()
        .scopeStyles(s -> s.part(ContentTabs.TAB, t -> t.underline())); // reject compiler.misc.inconvertible.types ContentTabs SearchPalette
  }

  // try ContentTabs.SELECTED_TAB inside ContentTabs.scopeStyles. See just api tabs
  void wrongOwner() {
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(CodeBlock.LINE, t -> t.fontWeight(700))); // reject compiler.misc.inconvertible.types CodeBlock ContentTabs
  }
}
