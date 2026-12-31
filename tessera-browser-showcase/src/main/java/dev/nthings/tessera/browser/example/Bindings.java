package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.TagElement;

/// Buttons that change the state of the view that `root` renders.
record Bindings(BrowserRoot root) {
  /// `button`, which applies `change` and renders the root when pressed.
  Content button(TagElement button, Runnable change) {
    return LiveElement.of(button).onClick(root.update(change));
  }
}
