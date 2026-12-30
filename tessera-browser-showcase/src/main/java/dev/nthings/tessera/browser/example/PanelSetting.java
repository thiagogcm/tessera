package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserStorage;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;

/// Edits always apply to the open panel, even when the browser refuses persistence.
final class PanelSetting {
  private final String label;
  private final String key;
  private final String fallback;
  private String value;
  private String status = "";

  PanelSetting(String label, String key, String fallback) {
    this.label = label;
    this.key = key;
    this.fallback = fallback;
    value = fallback;
  }

  String value() {
    return value;
  }

  void restore(BrowserStorage store) {
    value = fallback;
    status =
        switch (store.read(key)) {
          case BrowserStorage.Present(var text) -> {
            value = text;
            yield "Restored";
          }
          case BrowserStorage.Missing() -> "Using default";
          case BrowserStorage.Failure error -> problem("Read", error);
        };
  }

  LiveContent editor(BrowserRoot root, BrowserStorage store, String scope) {
    var field =
        LiveElement.of(Elements.input(InputType.TEXT))
            .bindValue(value)
            .onValueChange(text -> {
              value = text;
              status = "Unsaved";
            });
    return LiveElement.of(Elements.div().role(Role.GROUP).ariaLabel(label))
        .child(LiveElement.of(Elements.label().text(label)).child(field))
        .child(Elements.small(scope))
        .children(
            Ui.button("Save", root.update(() -> save(store))),
            Ui.button("Forget", root.update(() -> forget(store))))
        .child(Elements.p().role(Role.STATUS).text(status));
  }

  private void save(BrowserStorage store) {
    status =
        switch (store.write(key, value)) {
          case BrowserStorage.Success() -> "Saved";
          case BrowserStorage.Failure error -> problem("Save", error);
        };
  }

  private void forget(BrowserStorage store) {
    status =
        switch (store.remove(key)) {
          case BrowserStorage.Success() -> {
            value = fallback;
            yield "Using default";
          }
          case BrowserStorage.Failure error -> problem("Removal", error);
        };
  }

  private static String problem(String action, BrowserStorage.Failure error) {
    return action
        + " failed. "
        + switch (error.reason()) {
          case DENIED -> "Access denied.";
          case QUOTA -> "Storage full.";
          case UNEXPECTED -> error.message();
        };
  }
}
