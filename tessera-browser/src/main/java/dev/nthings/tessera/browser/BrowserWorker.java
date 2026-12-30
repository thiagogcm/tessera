package dev.nthings.tessera.browser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import org.jspecify.annotations.Nullable;

/// A dedicated JavaScript module worker started by [BrowserServices#worker]. Messages sent during
/// startup wait for the entry's top-level code, including any awaited work. The queue preserves
/// send order and holds up to 64 messages and 4 MiB of payload (two bytes per UTF-16 code unit for
/// text). A send that would exceed either limit throws [IllegalStateException] without disturbing
/// earlier sends. Sending after cancellation or failure also throws.
///
/// [#cancel()] terminates the worker, dropping pending messages and ignoring late replies. It is
/// safe to call repeatedly. Closing the owning root or removing its effect also cancels it.
public final class BrowserWorker implements Cancellable {
  private static final int MAX_MESSAGES = 64;
  private static final int MAX_BYTES = 4 * 1024 * 1024;

  private record Pending(String text, boolean binary) {}

  @FunctionalInterface
  interface Sender {
    void post(String text, boolean binary);
  }

  private final ArrayDeque<Pending> pending = new ArrayDeque<>();
  private int queued;
  private @Nullable Cancellable lifetime;
  private @Nullable Sender sender;

  BrowserWorker() {}

  void bind(Cancellable owner) {
    lifetime = owner;
  }

  /// Sends a JavaScript string.
  public void send(String text) {
    check(2L * text.length());
    send(text, false);
  }

  /// Copies the bytes now. The worker receives an ArrayBuffer. The caller can reuse the Java array
  /// immediately, including while the worker starts.
  public void send(byte[] bytes) {
    check(bytes.length);
    send(new String(bytes, StandardCharsets.ISO_8859_1), true);
  }

  private void check(long bytes) {
    if (lifetime == null) {
      throw new IllegalStateException("Worker has stopped");
    }
    if (sender == null) {
      if (pending.size() == MAX_MESSAGES || bytes > MAX_BYTES - queued) {
        throw new IllegalStateException("Worker startup queue exceeds 64 messages or 4 MiB");
      }
      queued += (int) bytes;
    }
  }

  private void send(String text, boolean binary) {
    if (sender == null) {
      pending.add(new Pending(text, binary));
    } else {
      sender.post(text, binary);
    }
  }

  void ready(Sender target) {
    sender = target;
    for (Pending next; (next = pending.poll()) != null; ) {
      target.post(next.text(), next.binary());
    }
  }

  @Override
  public void cancel() {
    if (lifetime != null) {
      lifetime.cancel();
    }
  }

  void dispose() {
    lifetime = null;
    sender = null;
    pending.clear();
  }
}
