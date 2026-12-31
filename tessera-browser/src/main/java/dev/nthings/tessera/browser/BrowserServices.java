package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Media;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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
  private final BrowserRoot root;
  private final List<Runnable> cleanups = new ArrayList<>();

  /// The pending callbacks and requests.
  private final Set<Task> active = new LinkedHashSet<>();

  private boolean disposed;

  BrowserServices(BrowserRoot root) {
    this.root = root;
  }

  /// The operations on the element bound to `element`. The handle keeps no node: each operation
  /// resolves the reference again, so it can be created before the element is committed.
  public BrowserElement element(ElementRef element) {
    return new BrowserElement(this, root, element);
  }

  /// Registers `cleanup` to run once when the owner is disposed, newest first. After disposal it
  /// runs immediately instead.
  public void onDispose(Runnable cleanup) {
    root.requireOutsideExpansion();
    if (disposed) {
      cleanup.run();
    } else {
      cleanups.add(cleanup);
    }
  }

  /// Runs every cleanup, even when an earlier one fails, then cancels the pending work.
  void dispose(List<RuntimeException> failures) {
    disposed = true;
    cleanups.reversed().forEach(cleanup -> Failures.attempt(failures, cleanup));
    cleanups.clear();
    List.copyOf(active).forEach(task -> Failures.attempt(failures, task::cancel));
  }

  /// One replaceable group of operations. Create it once after mount or in a committed effect, then
  /// keep it for the lifetime of that owner. Each replacement runs synchronously so a clipboard
  /// write retains the activating gesture.
  public Latest latest() {
    root.requireOutsideExpansion();
    var latest = new Latest();
    onDispose(latest::cancel);
    return latest;
  }

  /// Owns only the most recent group of requests, timers, subscriptions and result callbacks.
  public final class Latest implements Cancellable {
    private @Nullable BrowserServices current;

    private Latest() {}

    /// Retires the previous work before starting the next group. Use the supplied services for
    /// every operation in the group, including follow-up timers. A disposed owner starts nothing.
    public void replace(Effect work) {
      root.requireOutsideExpansion();
      if (disposed || root.closed()) {
        return;
      }
      var next = new BrowserServices(root);
      switchTo(next);
      // A cleanup may itself replace this group or close the owner.
      if (current != next || root.closed()) {
        return;
      }
      try {
        work.start(next);
      } catch (RuntimeException failure) {
        if (current == next) {
          cancel();
        }
        Failures.report("Starting replacement", root.hostId(), failure);
      }
    }

    /// Retires current callbacks, aborts cancellable work and runs its cleanups once. The group can
    /// be used again while its owner is active.
    @Override
    public void cancel() {
      root.requireOutsideExpansion();
      switchTo(null);
    }

    private void switchTo(@Nullable BrowserServices next) {
      var old = current;
      current = next;
      if (old != null) {
        var failures = new ArrayList<RuntimeException>();
        old.dispose(failures);
        Failures.reportAll(Failures.inRoot("Replacement cleanup failed", root.hostId()), failures);
      }
    }
  }

  // --- Scheduling ---------------------------------------------------------------------------

  /// Runs `task` once after `delay`.
  public Cancellable timeout(Duration delay, Runnable task) {
    var millis = millis(delay);
    var update = root.update(task);
    return start(handle -> releasing(Dom.timeout(millis, () -> handle.complete(update))));
  }

  /// Runs `task` every `period` until cancelled or disposed.
  public Cancellable interval(Duration period, Runnable task) {
    var millis = millis(period);
    var update = root.update(task);
    return start(handle -> releasing(Dom.interval(millis, () -> handle.run(update))));
  }

  /// Runs `task` once before the browser's next paint. Every frame task of the root runs in one
  /// batch, and the render they request commits before that frame paints, so a value advanced per
  /// frame is never shown a frame late.
  public Cancellable frame(Runnable task) {
    var update = root.update(task);
    return start(handle -> root.frame(() -> handle.complete(update)));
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
    private Runnable paint = NO_CLEANUP;

    private PreviewFrame() {}

    /// Replaces any pending paint. A submission during paint runs on the next frame.
    public void submit(Runnable latest) {
      if (disposed || root.closed()) {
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
      paint = NO_CLEANUP;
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
      var work = root.update(() -> run(task));
      var thread =
          Thread.startVirtualThread(() -> {
            handle.run(work);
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
      worker.bind(handle);
      var cleanup =
          Dom.worker(
              name,
              peer ->
                  handle.run(() -> worker.ready((data, binary) -> Dom.post(peer, data, binary))),
              (kind, value) ->
                  handle.run(
                      root.update(() -> {
                        var event = workerEvent(text(kind), text(value));
                        if (event instanceof WorkerEvent.Failure) {
                          handle.cancel();
                        }
                        receive.accept(event);
                      })));
      return () -> {
        worker.dispose();
        Dom.release(cleanup);
      };
    });
    return worker;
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
  /// its owner aborts it without invoking `onResult`.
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
          result -> handle.complete(root.update(() -> onResult.accept(result)));
      return releasing(
          Dom.fetch(
              url,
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
          () -> handle.complete(root.update(copied)),
          reason -> handle.complete(root.update(() -> failed.accept(text(reason)))));
      return NO_CLEANUP;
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
          event -> handle.run(root.update(() -> changed.accept(Dom.flag(event, "matches"))));
      return releasing(Dom.listen(Dom.matchMedia(query), "change", listener));
    });
  }

  /// Runs on native fragment changes, including Back and Forward. Read the initial target
  /// separately on mount with [BrowserElement#fragmentTarget]. History API writes do not emit
  /// hashchange.
  public Cancellable onFragmentChange(Runnable changed) {
    var update = root.update(changed);
    return start(handle -> releasing(Dom.listenFragment(() -> handle.run(update))));
  }

  // --- Ownership ----------------------------------------------------------------------------

  /// Starts work only while the owner is active; `work` begins the native operation and returns its
  /// cancellation.
  Cancellable start(Function<Task, Runnable> work) {
    root.requireOutsideExpansion();
    var task = new Task();
    if (!disposed && !root.closed()) {
      task.cleanup = work.apply(task);
      active.add(task);
    }
    return task;
  }

  static Runnable releasing(JSObject cleanup) {
    return () -> Dom.release(cleanup);
  }

  static final Runnable NO_CLEANUP = () -> {};

  /// One scheduled callback or request, pending while this host holds it.
  final class Task implements Cancellable {
    // Dropped once the task ends, so a retained handle does not keep the native work alive.
    private Runnable cleanup = NO_CLEANUP;

    /// Runs a repeating callback.
    void run(Runnable callback) {
      if (active.contains(this)) {
        root.run("Scheduled task", callback);
      }
    }

    /// Runs the final callback of one-shot work.
    void complete(Runnable callback) {
      if (end()) {
        root.run("Scheduled task", callback);
      }
    }

    /// Marks the work as done.
    ///
    /// @return whether it was still pending
    boolean end() {
      cleanup = NO_CLEANUP;
      return active.remove(this);
    }

    @Override
    public void cancel() {
      var ending = cleanup;
      if (end()) {
        ending.run();
      }
    }
  }
}
