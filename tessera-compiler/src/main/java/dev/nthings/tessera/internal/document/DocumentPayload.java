package dev.nthings.tessera.internal.document;

import dev.nthings.tessera.document.WasmActivation;

/// What only the static compiler knows about a linked node: the content of a leaf, or the role of
/// an element.
public sealed interface DocumentPayload {

  /// Trusted HTML, written as it is.
  record Html(String html) implements DocumentPayload {}

  /// The body of a `<script>` element of `type`.
  record Script(String type, String source) implements DocumentPayload {}

  /// Marks the element that hosts a Wasm mount.
  record MountHost(WasmActivation activation) implements DocumentPayload {}
}
