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
  // try Breadcrumbs.of(home, guide) with at least one link. See tessera api trail
  void emptyTrail() {
    Breadcrumbs.of();
  }

  // try LiveElement.of(button).onClick(handler) for Java events. See tessera api Button.onClick
  void liveActionOnPortableButton() {
    Button.of("Save").onClick(() -> {});
  }

  // try DocumentElement.of(div(), outline) for document children. See tessera api outline
  void wrongParent() {
    div().child(TableOfContents.of("Contents"));
  }

  // try ContentTabs.TAB.styles(t -> t.underline()) to keep the owner. See tessera api metric
  void wrongPresetOwner() {
    var line = CodeBlock.LINE.styles(t -> t.underline());
    ContentTabs.of("Format").scopeStyles(line);
  }

  // try ContentTabs.SELECTED_TAB inside ContentTabs.scopeStyles. See tessera api tabs
  void externalPartOnTabs() {
    var title = ComponentPart.of(Rejected.class, ":scope h2");
    ContentTabs.of("Format")
        .scopeStyles(s -> s.part(title, t -> t.fontWeight(700)));
  }

  // try TableOfContents.LINK inside TableOfContents.scopeStyles. See tessera api rail
  void breadcrumbInOutline() {
    TableOfContents.of("Contents")
        .scopeStyles(s -> s.part(Breadcrumbs.LINK, t -> t.underline()));
  }

  // try SearchPalette.INDEXED_RESULT for fetched links or AUTHORED_RESULT for items. See tessera api metadata
  void wrongResultOwner() {
    SearchPalette.of()
        .scopeStyles(s -> s.part(ContentTabs.TAB, t -> t.underline()));
  }
}
