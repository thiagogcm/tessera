package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.TagElement;

/// Live controls for a view that builds its part of a larger `Live.compose` layout. Use it only
/// while that layout is being built.
record Bindings(BrowserRoot root, Placer<LiveContent> at) {
  IntoElement place(LiveContent content) {
    return at.place(content);
  }

  /// `button`, which applies `change` and renders the root when pressed.
  IntoElement button(TagElement button, Runnable change) {
    return at.place(LiveElement.of(button).onClick(root.update(change)));
  }
}
