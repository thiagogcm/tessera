package dev.nthings.tessera.document;

/// When a page starts the Java application of a mount ([Documents#wasmMount(String, String,
/// WasmBundle, WasmActivation, DocumentContent)]). Hosts of the same bundle start together at their
/// first trigger. External output defers the launcher and image until then. Inline output delivers
/// both with the HTML. The bootstrap runs on page load in either mode.
public enum WasmActivation {
  /// As soon as the page has loaded.
  LOAD,

  /// When the host comes near the viewport.
  VISIBLE,

  /// When the visitor first presses a [Documents#wasmStart] button. For external output the
  /// fallback should say what the press downloads.
  PRESS
}
