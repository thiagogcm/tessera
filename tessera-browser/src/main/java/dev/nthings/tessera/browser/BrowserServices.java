package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;
import org.graalvm.webimage.api.JSValue;
import org.jspecify.annotations.Nullable;

/// Browser services bound to one owner: a mounted root, from [BrowserRoot#services()], or one of
/// its effects, from [Effect#start(BrowserServices)].
///
/// Element operations take an [ElementRef] bound in the root's committed tree and resolve it at
/// call time within the root's host, so application code never holds a native object and cannot
/// reach an element of another root. Resolving a reference that the committed tree does not bind,
/// or using a closed root, throws `IllegalStateException`. [#hold] allows an unbound reference and
/// keeps a gesture's target available for cleanup after replacement or disposal. The browser
/// reports unsupported operations such as showing a `<div>` without `popover` as a popover.
///
/// Start browser work in [Live#effect] or an event handler. Starting work, registering cleanup or
/// resolving a DOM element during view expansion throws `IllegalStateException`.
///
/// Scheduled callbacks and request completions run only while the owner is active, then invalidate
/// the root, like [BrowserRoot#update(Runnable)]. [#pollVisible] invalidates only on change.
/// [#previewFrame()] and [#afterRender(Runnable)] tasks do not invalidate it again. Disposing the
/// owner, by closing the root or removing the effect, runs its [#onDispose(Runnable)] cleanups,
/// cancels its pending callbacks and aborts its requests.
public final class BrowserServices {
  private final BrowserRoot root;
  private final List<Runnable> cleanups = new ArrayList<>();

  /// The pending callbacks and requests.
  private final Set<Task> active = new LinkedHashSet<>();

  private boolean disposed;

  BrowserServices(BrowserRoot root) {
    this.root = root;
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

  /// Poll immediately on entry and every period while this element intersects the viewport of a
  /// visible page. Return true from the poll to request a render. Re-entry starts a fresh interval
  /// without replaying missed ticks. Bind in an effect that owns the node.
  public Cancellable pollVisible(ElementRef element, Duration period, BooleanSupplier changed) {
    int delay = millis(period);
    if (delay == 0) {
      throw new IllegalArgumentException("Use a refresh period of at least one millisecond");
    }
    Runnable poll =
        () -> {
          if (changed.getAsBoolean()) {
            root.invalidate();
          }
        };
    return start(handle ->
        releasing(Dom.visibleInterval(root.resolve(element), delay, () -> handle.run(poll))));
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

  /// Writes a finite unitless number to a dedicated preview property on a committed element. Give
  /// it a stylesheet default and consume it with [dev.nthings.tessera.css.CssNumber#property]. Keep
  /// it separate from declarative live styles. The override lasts until cleared or the node is
  /// replaced.
  public void previewNumber(ElementRef element, CustomProperty property, double number) {
    setPreview(root.resolve(element), property, number);
  }

  private static void setPreview(JSObject node, CustomProperty property, double number) {
    if (!Double.isFinite(number)) {
      throw new IllegalArgumentException("Preview number must be finite");
    }
    Dom.setStyleNumber(node, property.toCss(), number);
  }

  /// Restores the stylesheet default after a gesture completes or is cancelled.
  public void clearPreview(ElementRef element, CustomProperty property) {
    Dom.removeStyleProperty(root.resolve(element), property.toCss());
  }

  /// Holds the node now bound to `element` for one gesture. Other operations resolve a reference
  /// when called, so after a keyed replacement they reach the new node or fail. A held element
  /// always reaches the node that received the preview and the pointer. Empty when the committed
  /// tree does not bind the reference.
  public Optional<HeldElement> hold(ElementRef element) {
    root.requireOpen();
    root.requireOutsideExpansion();
    return Optional.ofNullable(root.findReference(element)).map(HeldElement::new);
  }

  /// A node held by a gesture, even after a render replaces it. Drop it when the gesture ends.
  public static final class HeldElement {
    private final JSObject node;

    private HeldElement(JSObject node) {
      this.node = node;
    }

    /// As [BrowserServices#previewNumber] on this node.
    public void previewNumber(CustomProperty property, double number) {
      setPreview(node, property, number);
    }

    /// As [BrowserServices#clearPreview] on this node.
    public void clearPreview(CustomProperty property) {
      Dom.removeStyleProperty(node, property.toCss());
    }

    /// Releases capture early if this node still owns the pointer.
    public void releasePointer(int pointerId) {
      Dom.releasePointer(node, pointerId);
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

  private static int millis(Duration duration) {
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

  private static String text(Object value) {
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

  // --- Focus and selection ------------------------------------------------------------------

  public void focus(ElementRef element) {
    Dom.focus(root.resolve(element));
  }

  /// Scrolls just far enough to show `element`, within the scroll padding of its scrollers. Does
  /// nothing while all of it is visible.
  public void scrollIntoView(ElementRef element) {
    Dom.scrollIntoView(root.resolve(element));
  }

  public boolean focused(ElementRef element) {
    return Dom.same(root.resolve(element), Dom.activeElement());
  }

  public TextSelection selection(ElementRef control) {
    var node = textControl(control);
    return new TextSelection(
        (int) Dom.number(node, "selectionStart"),
        (int) Dom.number(node, "selectionEnd"),
        Dom.string(node, "selectionDirection"));
  }

  /// Selects characters `start` (inclusive) to `end` (exclusive) of a text input or textarea.
  public void select(ElementRef control, int start, int end) {
    Dom.setSelection(textControl(control), start, end);
  }

  public void selectAll(ElementRef control) {
    Dom.selectAll(textControl(control));
  }

  private JSObject textControl(ElementRef control) {
    var node = root.resolve(control);
    if (!Dom.hasSelection(node)) {
      throw new IllegalArgumentException(control + " is not a text input or textarea");
    }
    return node;
  }

  // --- Dialogs and popovers -----------------------------------------------------------------

  /// Opens a `<dialog>` modally; a no-op when it already is. Call it from a user event handler so
  /// that focus moves into the dialog within the user's activation. Closing the dialog returns
  /// focus to the element that had it.
  public void showModal(ElementRef dialog) {
    Dom.showModal(root.resolve(dialog));
  }

  /// Opens a `<dialog>` without making the rest of the page inert; a no-op when it already is.
  public void show(ElementRef dialog) {
    Dom.show(root.resolve(dialog));
  }

  /// Closes a `<dialog>`; a no-op when it is closed. The browser fires its `close` event.
  public void close(ElementRef dialog) {
    Dom.closeDialog(root.resolve(dialog));
  }

  public boolean open(ElementRef dialogOrPopover) {
    var node = root.resolve(dialogOrPopover);
    return Dom.flag(node, "open") || Dom.popoverOpen(node);
  }

  /// Shows the popover bound to `popover`; a no-op when it is open.
  public void showPopover(ElementRef popover) {
    Dom.showPopover(root.resolve(popover), null);
  }

  /// Hides the popover bound to `popover`; a no-op when it is hidden.
  public void hidePopover(ElementRef popover) {
    Dom.hidePopover(root.resolve(popover));
  }

  /// Toggles the popover bound to `popover` and returns whether it is open afterwards.
  public boolean togglePopover(ElementRef popover) {
    return Dom.togglePopover(root.resolve(popover));
  }

  // --- Media --------------------------------------------------------------------------------

  /// Starts playback of an `<audio>` or `<video>`. `playing` runs once playback has started;
  /// `failed` receives the browser's reason, for example an autoplay policy rejection.
  public void play(ElementRef media, Runnable playing, Consumer<String> failed) {
    var node = mediaElement(media);
    start(handle -> {
      Dom.play(
          node,
          () -> handle.complete(root.update(playing)),
          reason -> handle.complete(root.update(() -> failed.accept(text(reason)))));
      // A play request cannot be withdrawn; cancelling only drops its callbacks.
      return () -> {};
    });
  }

  public void pause(ElementRef media) {
    Dom.pause(mediaElement(media));
  }

  public void seek(ElementRef media, double seconds) {
    Dom.seek(mediaElement(media), seconds);
  }

  public void muted(ElementRef media, boolean muted) {
    Dom.mute(mediaElement(media), muted);
  }

  public MediaState media(ElementRef media) {
    var node = mediaElement(media);
    return new MediaState(
        Dom.flag(node, "paused"),
        Dom.flag(node, "ended"),
        Dom.flag(node, "muted"),
        Dom.number(node, "currentTime"),
        Dom.number(node, "duration"),
        Dom.number(node, "volume"));
  }

  private JSObject mediaElement(ElementRef media) {
    var node = root.resolve(media);
    if (!Dom.isMedia(node)) {
      throw new IllegalArgumentException(media + " is not an <audio> or <video>");
    }
    return node;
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

  /// Whether these CSS keyframes are running on the committed element itself, including the delay.
  /// Read in [#afterRender] to skip waiting when the browser started no animation.
  public boolean animating(ElementRef element, Keyframes frames) {
    return Dom.running(root.resolve(element), "animationName", frames.name());
  }

  /// Whether this exact CSS property is transitioning on the committed element itself, including
  /// the delay. Read in [#afterRender] to handle an unchanged value or zero duration. As with
  /// [TransitionEvent#propertyName], use the longhand the browser reports.
  public boolean transitioning(ElementRef element, Animatable property) {
    return Dom.running(root.resolve(element), "transitionProperty", property.toCss());
  }

  /// Whether the URL fragment names this committed element, including after replacing fallback
  /// content. Only the element's current id is considered.
  public boolean fragmentTarget(ElementRef element) {
    return Dom.fragmentTarget(root.resolve(element));
  }

  /// Navigate to an element as a same-page link would. Use for stable, addressable items picked on
  /// a shared canvas or SVG surface. Back and Forward stay native.
  public void goToFragment(ElementRef element) {
    Dom.goToFragment(root.resolve(element));
  }

  /// Runs on native fragment changes, including Back and Forward. Read the initial target
  /// separately on mount with [#fragmentTarget]. History API writes do not emit hashchange.
  public Cancellable onFragmentChange(Runnable changed) {
    var update = root.update(changed);
    return start(handle -> releasing(Dom.listenFragment(() -> handle.run(update))));
  }

  /// Return keyboard focus to the originating link when Back revisits a same-page fragment entry.
  /// Bind once in an effect to a stable region containing the links. Uses the Navigation API where
  /// available, leaves native history and scrolling intact, and skips removed or repurposed links.
  /// Focus moved elsewhere during traversal takes precedence.
  public Cancellable restoreFragmentFocus(ElementRef region) {
    return start(_ -> releasing(Dom.restoreFragmentFocus(root.resolve(region))));
  }

  /// Measures the committed element in viewport CSS pixels.
  public Bounds bounds(ElementRef element) {
    return measure(root.resolve(element));
  }

  private static Bounds measure(JSObject node) {
    var box = Dom.bounds(node);
    return new Bounds(
        Dom.number(box, "left"),
        Dom.number(box, "top"),
        Dom.number(box, "width"),
        Dom.number(box, "height"));
  }

  /// Maps viewport CSS pixels into local SVG units, including viewBox and ancestor transforms.
  /// Empty if the element has no invertible 2D screen matrix.
  public Optional<SvgPoint> svgPoint(ElementRef element, double clientX, double clientY) {
    var point = Dom.svgPoint(root.resolve(element), clientX, clientY);
    return point == null
        ? Optional.empty()
        : Optional.of(new SvgPoint(Dom.number(point, "x"), Dom.number(point, "y")));
  }

  /// Routes subsequent events for an active pointer to this element, even outside its bounds. Call
  /// synchronously during pointer down. The browser releases on pointer up or cancellation.
  public void capturePointer(ElementRef element, int pointerId) {
    Dom.capturePointer(root.resolve(element), pointerId);
  }

  /// Releases capture early if this element still owns the pointer.
  public void releasePointer(ElementRef element, int pointerId) {
    Dom.releasePointer(root.resolve(element), pointerId);
  }

  /// Reports the initial border box and subsequent resizes of this DOM node until cancelled or
  /// disposed. Start in a keyed effect that shares the node's lifetime. A scroll or transform alone
  /// does not trigger a resize. Each notification invalidates the root.
  public Cancellable observeSize(ElementRef element, Consumer<Bounds> changed) {
    return start(handle -> {
      var node = root.resolve(element);
      return releasing(
          Dom.observeSize(
              node,
              () ->
                  handle.run(() -> {
                    root.update(() -> changed.accept(measure(node))).run();
                  })));
    });
  }

  // --- Ownership ----------------------------------------------------------------------------

  /// Starts work only while the owner is active; `work` begins the native operation and returns its
  /// cancellation.
  private Cancellable start(Function<Task, Runnable> work) {
    root.requireOutsideExpansion();
    var task = new Task();
    if (!disposed && !root.closed()) {
      task.cleanup = work.apply(task);
      active.add(task);
    }
    return task;
  }

  private static Runnable releasing(JSObject cleanup) {
    return () -> Dom.release(cleanup);
  }

  private static final Runnable NO_CLEANUP = () -> {};

  /// One scheduled callback or request, pending while this host holds it.
  private final class Task implements Cancellable {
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
