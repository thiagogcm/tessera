package dev.nthings.tessera.document;

/// When a page starts the Java application of a mount ([Documents#wasmMount(String, String,
/// WasmBundle, WasmActivation, DocumentContent)]). Until then the page shows the fallback and
/// downloads nothing of the bundle.
public enum WasmActivation {
  /// As soon as the page has loaded.
  LOAD,

  /// When the host comes near the viewport.
  VISIBLE,

  /// When the visitor first presses a button of the fallback, for an application too large to send
  /// to everyone who opens the page. The fallback should say what the press downloads.
  PRESS
}
