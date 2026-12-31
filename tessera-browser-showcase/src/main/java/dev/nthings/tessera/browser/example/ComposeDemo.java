package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveDialog;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTabs;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/// Live content placed inside portable components: an order card holds live tabs, whose panels hold
/// a button and controlled fields the application reorders, and a dialog holds a field and the
/// button that confirms it. Ctrl+Enter in the details swaps the two fields.
final class ComposeDemo {
  private final List<String> fields = new ArrayList<>(List.of("Note", "Reference"));
  private final Map<String, String> values = new HashMap<>();
  private String status = "open";
  private boolean confirming;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ComposeDemo()::view);
  }

  private Content view(LiveContext context) {
    var root = context.root();
    return Card.of("Order")
        .scopeId("order")
        .headingLevel(2)
        .body(
            Elements.p("Status: " + status),
            LiveTabs.of(
                ContentTabs.of("Order sections")
                    .scopeId("sections")
                    .tab(
                        "summary",
                        "Summary",
                        Ui.button("Cancel order", root.update(() -> confirming = true)))
                    .tab("details", "Details", details(root))),
            confirmation(root));
  }

  /// The controlled fields in application order; each keeps its node, focus and text when it moves.
  private Content details(BrowserRoot root) {
    return Card.of("Details")
        .scopeId("details")
        .body(fields.stream().map(name -> field(root, name).key(name)).toArray(Content[]::new));
  }

  private LiveElement field(BrowserRoot root, String name) {
    return LiveElement.of(Elements.div())
        .child(input(root, name))
        .child(Elements.p(name + ": " + values.getOrDefault(name, "")));
  }

  private LiveElement input(BrowserRoot root, String name) {
    return LiveElement.of(Forms.input(name, InputType.TEXT).ariaLabel(name))
        .bindValue(values.getOrDefault(name, ""))
        .onValueChange(value -> values.put(name, value))
        .on(
            Events.KEYDOWN,
            event -> {
              if (event.key().equals("Enter") && event.ctrlKey()) {
                fields.add(fields.removeFirst());
                root.invalidate();
              }
            });
  }

  private Content confirmation(BrowserRoot root) {
    return LiveDialog.of(
            Modal.of("Cancel this order?")
                .scopeId("confirmation")
                .body(input(root, "Reason"))
                .actions(
                    Ui.button(
                        "Confirm",
                        root.update(() -> {
                          status = "cancelled, " + values.get("Reason");
                          confirming = false;
                        }))))
        .bindOpen(confirming)
        .onDismiss(() -> confirming = false);
  }
}
