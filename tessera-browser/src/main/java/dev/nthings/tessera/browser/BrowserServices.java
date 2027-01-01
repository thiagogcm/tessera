package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.mount.Failures;
import dev.nthings.tessera.internal.mount.Lifetime;
import dev.nthings.tessera.internal.mount.MountedRoot;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;
import org.graalvm.webimage.api.JSValue;
import org.jspecify.annotations.Nullable;

/// Browser services bound to one owner: a mounted root, from [BrowserRoot#services()], or one of
/// its effects, from [Effect#start(BrowserServices)].
///
/// [#element(ElementRef)] gives the operations on one element of the committed tree: focus,
/// dialogs, playback, geometry and gestures.
///
/// Start browser work in [Live#effect] or an event handler. Starting work, registering cleanup or
/// resolving a DOM element during view expansion throws `IllegalStateException`.
///
/// Scheduled callbacks and request completions run only while the owner is active, then invalidate
/// the root, like [BrowserRoot#update(Runnable)]. [BrowserElement#pollVisible] invalidates only on
/// change. [#previewFrame()] and [#afterRender(Runnable)] tasks do not invalidate it again.
/// Disposing the owner, by closing the root or removing the effect, runs its [#onDispose(Runnable)]
/// cleanups, cancels its pending callbacks and aborts its requests.
public final class BrowserServices {
  private final Lifetime lifetime;
  private final MountedRoot root;

  BrowserServices(Lifetime lifetime) {
    this.lifetime = lifetime;
    this.root = lifetime.root();
  }

  /// The operations on the element bound to `element`. The handle keeps no node: each operation
  /// resolves the reference again, so it can be created before the element is committed.
  public BrowserElement element(ElementRef element) {
    return new BrowserElement(lifetime, element);
  }

  /// Registers `cleanup` to run once when the owner is disposed, newest first. After disposal it
  /// runs immediately instead.
  public void onDispose(Runnable cleanup) {
    lifetime.onDispose(cleanup);
  }

  /// One replaceable group of operations. Create it once after mount or in a committed effect, then
  /// keep it for the lifetime of that owner. Each replacement runs synchronously so a clipboard
  /// write retains the activating gesture.
  public Latest latest() {
    root.requireOutsideExpansion();
    var latest = new Latest();
    lifetime.adopt(failures -> latest.switchTo(null, failures));
    return latest;
  }

  /// Owns only the most recent group of requests, timers, subscriptions and result callbacks.
  public final class Latest implements Cancellable {
    private @Nullable Lifetime current;

    private Latest() {}

    /// Retires the previous work before starting the next group. Use the supplied services for
    /// every operation in the group, including follow-up timers. A disposed owner starts nothing.
    public void replace(Effect work) {
      root.requireOutsideExpansion();
      if (lifetime.ended()) {
        return;
      }
      var next = new Lifetime(root);
      retireFor(next);
      // A cleanup may itself replace this group or close the owner.
      if (current != next || root.closed()) {
        return;
      }
      var failures = new ArrayList<RuntimeException>();
      next.begin(owner -> work.start(new BrowserServices(owner)), failures);
      Failures.reportAll("Replacement failed to start", root.hostId(), failures);
    }

    /// Retires current callbacks, aborts cancellable work and runs its cleanups once. The group can
    /// be used again while its owner is active.
    @Override
    public void cancel() {
      root.requireOutsideExpansion();
      retireFor(null);
    }

    private void retireFor(@Nullable Lifetime next) {
      var failures = new ArrayList<RuntimeException>();
      switchTo(next, failures);
      Failures.reportAll("Replacement cleanup failed", root.hostId(), failures);
    }

    /// Disposes the current work, leaving the report of its failures to the caller.
    private void switchTo(@Nullable Lifetime next, List<RuntimeException> failures) {
      var old = current;
      current = next;
      if (old != null) {
        old.dispose(failures);
      }
    }
  }

  // --- Scheduling ---------------------------------------------------------------------------

  /// Runs `task` once after `delay`.
  public Cancellable timeout(Duration delay, Runnable task) {
    var millis = millis(delay);
    return start(
        handle -> Lifetime.releasing(Dom.timeout(millis, () -> handle.completeUpdate(task))));
  }

  /// Runs `task` every `period` until cancelled or disposed.
  public Cancellable interval(Duration period, Runnable task) {
    var millis = millis(period);
    return start(handle -> Lifetime.releasing(Dom.interval(millis, () -> handle.update(task))));
  }

  /// Runs `task` once before the browser's next paint. Every frame task of the root runs in one
  /// batch, and the render they request commits before that frame paints, so a value advanced per
  /// frame is never shown a frame late.
  public Cancellable frame(Runnable task) {
    return start(handle -> root.frame(() -> handle.completeUpdate(task)));
  }

  /// A reusable slot for visual feedback. Keep one per independent gesture or overlay.
  public PreviewFrame previewFrame() {
    return new PreviewFrame();
  }

  /// A pending paint, cancelled on owner disposal. Unlike [BrowserServices#frame(Runnable)],
  /// submitting a preview does not request a render. Capture sample values in the task, never the
  /// native event.
  public final class PreviewFrame implements Cancellable {
    private @Nullable Cancellable pending;
    private Runnable paint = Lifetime.NO_CLEANUP;

    private PreviewFrame() {}

    /// Replaces any pending paint. A submission during paint runs on the next frame.
    public void submit(Runnable latest) {
      if (lifetime.ended()) {
        return;
      }
      root.requireOutsideExpansion();
      paint = latest;
      if (pending == null) {
        pending =
            start(handle -> {
              var cancel = root.frame(() -> handle.complete(this::flush));
              return () -> {
                cancel.run();
                reset();
              };
            });
      }
    }

    private void flush() {
      var next = paint;
      reset();
      next.run();
    }

    private void reset() {
      pending = null;
      paint = Lifetime.NO_CLEANUP;
    }

    /// Discards the pending paint. This slot can be reused.
    @Override
    public void cancel() {
      if (pending != null) {
        pending.cancel();
      }
    }
  }

  /// Runs `task` once after the next committed render, when the committed tree contains the
  /// elements that render placed, for example to focus an element it created. Requests that render;
  /// does not invalidate the root again afterwards.
  public Cancellable afterRender(Runnable task) {
    return start(handle -> root.afterRender(() -> handle.complete(task)));
  }

  /// Runs `task` on a virtual thread, where it may wait: for a lock, a queue, a future or a time.
  /// The page stays responsive while it waits, but not while it computes, because the browser runs
  /// all Java code in turns.
  ///
  /// The root renders when `task` ends. To show progress before that, call
  /// [BrowserRoot#invalidate()]. Cancelling the thread or disposing its owner interrupts it.
  public Cancellable thread(BlockingTask task) {
    return start(handle -> {
      var thread =
          Thread.startVirtualThread(() -> {
            handle.update(() -> run(task));
            handle.end();
          });
      return thread::interrupt;
    });
  }

  private static void run(BlockingTask task) {
    try {
      task.run();
    } catch (InterruptedException _) {
      // The task was asked to stop, and did.
    }
  }

  static int millis(Duration duration) {
    if (duration.isNegative()) {
      throw new IllegalArgumentException("Duration must not be negative: " + duration);
    }
    return Math.toIntExact(duration.toMillis());
  }

  /// Starts the dedicated module worker declared as `name` on this page. Use it for computation
  /// that must leave the UI responsive. [#thread(BlockingTask)] can wait but still computes on the
  /// UI thread. The JavaScript module can use Wasm. Java closures stay on the page.
  ///
  /// Send immediately or later with the returned [BrowserWorker]. Each event requests a render.
  /// [WorkerEvent.Failure] stops the worker before delivery. Removing the owner cancels it.
  public BrowserWorker worker(String name, Consumer<WorkerEvent> receive) {
    var worker = new BrowserWorker();
    start(handle -> {
      worker.bind(handle::cancel);
      var cleanup =
          Dom.worker(
              name,
              peer ->
                  handle.run(() -> worker.ready((data, binary) -> Dom.post(peer, data, binary))),
              null,
              (kind, value) ->
                  handle.update(() -> {
                    var event = workerEvent(text(kind), text(value));
                    if (event instanceof WorkerEvent.Failure) {
                      handle.cancel();
                    }
                    receive.accept(event);
                  }));
      return () -> {
        worker.dispose();
        Dom.release(cleanup);
      };
    });
    return worker;
  }

  /// Start independent Web Images for partitioned numerical work. Each submission produces one
  /// ordered result. Only failures automatically invalidate the component tree.
  public NumericWorkers numericWorkers(
      String name, int partitions, Consumer<WorkerEvent.Failure> failed) {
    var workers = new NumericWorkers(name, partitions, failed);
    start(handle -> workers.start(handle));
    return workers;
  }

  private static WorkerEvent workerEvent(String kind, String data) {
    return switch (kind) {
      case "text" -> new WorkerEvent.Text(data);
      case "bytes" -> new WorkerEvent.Bytes(data.getBytes(StandardCharsets.ISO_8859_1));
      default -> new WorkerEvent.Failure(WorkerEvent.Stage.valueOf(kind), data);
    };
  }

  // --- Requests -----------------------------------------------------------------------------

  /// Fetches `url` as text with `GET` and delivers one [FetchResult] while the request is active:
  /// [FetchResult.Ok] on a 2xx status, [FetchResult.HttpError] on a non-2xx HTTP response, or
  /// [FetchResult.NetworkError] when no response was received. Cancelling the request or disposing
  /// its owner aborts it without invoking `onResult`. Like a link, a `url` that starts with `/`
  /// starts at the site root, also when the site is published in a directory of its origin.
  public Cancellable fetchText(String url, Consumer<FetchResult<String>> onResult) {
    return fetch(url, false, body -> body, onResult);
  }

  /// Fetches `url` as bytes, and otherwise like [#fetchText(String, Consumer)].
  public Cancellable fetchBytes(String url, Consumer<FetchResult<byte[]>> onResult) {
    return fetch(url, true, body -> body.getBytes(StandardCharsets.ISO_8859_1), onResult);
  }

  /// `read` turns the text that [Dom#fetch] delivers into the body.
  private <T> Cancellable fetch(
      String url, boolean binary, Function<String, T> read, Consumer<FetchResult<T>> onResult) {
    return start(handle -> {
      Consumer<FetchResult<T>> deliver =
          result -> handle.completeUpdate(() -> onResult.accept(result));
      return Lifetime.releasing(
          Dom.fetch(
              root.basePath().url(url),
              binary,
              body -> deliver.accept(new FetchResult.Ok<>(read.apply(text(body)))),
              (status, message) -> {
                var code = JSValue.checkedCoerce(status, Integer.class);
                var detail = text(message);
                deliver.accept(
                    code > 0
                        ? new FetchResult.HttpError<>(code, detail)
                        : new FetchResult.NetworkError<>(detail));
              }));
    });
  }

  static String text(Object value) {
    return JSValue.checkedCoerce(value, String.class);
  }

  // --- Clipboard ----------------------------------------------------------------------------

  /// Starts a clipboard write during the user event handler that calls it. While the owner is
  /// active, one callback runs asynchronously and requests a render: `copied` on success or
  /// `failed` with the reason. Disposal drops the callback but cannot undo the write.
  public void copyText(String text, Runnable copied, Consumer<String> failed) {
    start(handle -> {
      Dom.copyText(
          text,
          () -> handle.completeUpdate(copied),
          reason -> handle.completeUpdate(() -> failed.accept(text(reason))));
      return Lifetime.NO_CLEANUP;
    });
  }

  // --- Storage ------------------------------------------------------------------------------

  /// Synchronous string storage shared by the origin across browser sessions.
  public BrowserStorage localStorage() {
    return new BrowserStorage(root, "localStorage");
  }

  /// Synchronous string storage for this origin in the current tab's page session.
  public BrowserStorage sessionStorage() {
    return new BrowserStorage(root, "sessionStorage");
  }

  /// Whether the same media query used by CSS currently matches the browser.
  public boolean matchesMedia(Media media) {
    return matchesMedia(media.query());
  }

  /// Evaluates a browser media query such as `(prefers-color-scheme: dark)` without an `@media`
  /// prefix. This reports the system preference even if the application selected its own theme.
  public boolean matchesMedia(String query) {
    root.requireOpen();
    return Dom.flag(Dom.matchMedia(query), "matches");
  }

  /// Read [#matchesMedia(Media)] first. Delivers the new match and requests a render on each change
  /// until cancelled or disposed. There is no initial notification.
  public Cancellable onMediaChange(Media media, Consumer<Boolean> changed) {
    return onMediaChange(media.query(), changed);
  }

  /// As [#onMediaChange(Media, Consumer)] for a browser query such as `(prefers-contrast: more)`.
  public Cancellable onMediaChange(String query, Consumer<Boolean> changed) {
    return start(handle -> {
      Consumer<JSObject> listener =
          event -> handle.update(() -> changed.accept(Dom.flag(event, "matches")));
      return Lifetime.releasing(Dom.listen(Dom.matchMedia(query), "change", listener));
    });
  }

  /// Runs on native fragment changes, including Back and Forward. Read the initial target
  /// separately on mount with [BrowserElement#fragmentTarget]. History API writes do not emit
  /// hashchange.
  public Cancellable onFragmentChange(Runnable changed) {
    return start(handle ->
        Lifetime.releasing(Dom.listen(Dom.window(), "hashchange", _ -> handle.update(changed))));
  }

  private Cancellable start(Function<Lifetime.Task, Runnable> work) {
    return lifetime.start(work)::cancel;
  }
}
