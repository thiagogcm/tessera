package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import java.util.LinkedHashSet;
import java.util.Set;

/// A view that can render page-level ids already used elsewhere on the page: by the second entry's
/// root (`shared-id`), by the host page (`page-note`) or by its own mount host. Each rejects the
/// render.
final class CollisionsDemo {
  private final String host;
  private final Set<String> claims = new LinkedHashSet<>();
  private int updates;

  private CollisionsDemo(String host) {
    this.host = host;
  }

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new CollisionsDemo(host)::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    return LiveElement.of(
            Elements.section()
                .ariaLabel("Page ids")
                .children(
                    Elements.h2().text("Page ids"),
                    Elements.p().role(Role.STATUS).text("Updates: " + updates)))
        .children(
            Ui.button("Update", root.update(() -> updates++)),
            Ui.button("Claim second entry id", root.update(() -> claims.add("shared-id"))),
            Ui.button("Claim page id", root.update(() -> claims.add("page-note"))),
            Ui.button("Claim host id", root.update(() -> claims.add(host))),
            Ui.button("Release ids", root.update(claims::clear)))
        .children(
            claims.stream()
                .map(id -> LiveContent.of(Elements.p("Claimed").id(ElementRef.page(id)))));
  }
}
