package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;

final class WaterfallDemo {
  private final Checkout checkout = new Checkout();
  private String selected = "request";
  private boolean longest;

  static IntoElement fallback() {
    var data = new Checkout();
    var panel = data.panel().child(data.rows(Checkout.FULL, "", false));
    for (var row : data.trace.rows()) {
      panel.child(data.detail(row).id(row.value().detail()));
    }
    return panel;
  }

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new WaterfallDemo()::view);
  }

  private void restore(BrowserServices services) {
    selected =
        checkout.trace.rows().stream()
            .filter(row -> services.fragmentTarget(row.value().detail()))
            .findFirst()
            .map(row -> row.key())
            .orElse("request");
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var inspector = Elements.aside().ariaLabel("Span details");
    // Keep every public fragment addressable, including while the selected row is off screen.
    for (var row : checkout.trace.rows()) {
      inspector.child(Elements.span().id(row.value().detail()));
    }
    inspector.child(checkout.detail(checkout.trace.find(selected).orElseThrow()).role(Role.STATUS));
    return LiveElement.of(checkout.panel())
        .child(
            Ui.button(
                longest ? "Order by start" : "Longest first",
                root.update(() -> longest = !longest)))
        .child(checkout.rows(Checkout.FULL, selected, longest))
        .child(inspector)
        .child(
            Live.effect(
                "selection",
                services -> {
                  services.onFragmentChange(() -> restore(services));
                  root.update(() -> restore(services)).run();
                }));
  }
}
