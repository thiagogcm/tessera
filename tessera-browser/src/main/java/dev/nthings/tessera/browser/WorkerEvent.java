package dev.nthings.tessera.browser;

/// A message or terminal failure from a [BrowserWorker]. Each event requests a render while the
/// owner is active. Cancellation is silent.
public sealed interface WorkerEvent {
  /// A JavaScript string.
  record Text(String value) implements WorkerEvent {}

  /// An ArrayBuffer or the bytes covered by a typed array or DataView. The receiver owns this copy.
  record Bytes(byte[] value) implements WorkerEvent {}

  /// Where a failure occurred.
  enum Stage {
    /// No matching entry, worker creation failed or the module could not finish loading.
    STARTUP,
    /// Uncaught error after the entry loaded.
    RUNTIME,
    /// The browser could not deliver a message or the worker sent an unsupported value.
    DECODE
  }

  /// The worker has stopped. The application decides whether to try again.
  record Failure(Stage stage, String message) implements WorkerEvent {}
}
