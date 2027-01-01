package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.CustomProperty;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.mount.Lifetime;
import dev.nthings.tessera.internal.mount.MountedRoot;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;

/// One element of a root's committed tree, from [BrowserServices#element(ElementRef)].
///
/// Each operation resolves the reference when it is called, within the root's host. Application
/// code never holds a native object and cannot reach an element of another root. Resolving a
/// reference that the committed tree does not bind, or using a closed root, throws
/// `IllegalStateException`. [#hold] allows an unbound reference and keeps a gesture's target
/// available for cleanup after replacement or disposal. The browser reports unsupported operations
/// such as showing a `<div>` without `popover` as a popover.
///
/// Work that continues after the call, such as [#observeSize] or [#play], belongs to the owner of
/// the services that created this handle; once that owner is gone, starting it does nothing.
public final class BrowserElement {
  private final Lifetime lifetime;
  private final MountedRoot root;
  private final ElementRef element;

  BrowserElement(Lifetime lifetime, ElementRef element) {
    this.lifetime = lifetime;
    this.root = lifetime.root();
    this.element = element;
  }

  private Cancellable start(Function<Lifetime.Task, Runnable> work) {
    return lifetime.start(work)::cancel;
  }

  private JSObject node() {
    return root.resolve(element);
  }

  // --- Focus and selection -----------------------------------------------------------------

  public void focus() {
    Dom.focus(node());
  }

  public boolean focused() {
    return Dom.same(node(), Dom.activeElement());
  }

  /// Scrolls just far enough to show the element, within the scroll padding of its scrollers. Does
  /// nothing while all of it is visible.
  public void scrollIntoView() {
    Dom.scrollIntoView(node());
  }

  public TextSelection selection() {
    var node = textControl();
    return new TextSelection(
        (int) Dom.number(node, "selectionStart"),
        (int) Dom.number(node, "selectionEnd"),
        Dom.string(node, "selectionDirection"));
  }

  /// Selects characters `start` (inclusive) to `end` (exclusive) of a text input or textarea.
  public void select(int start, int end) {
    Dom.setSelection(textControl(), start, end);
  }

  public void selectAll() {
    Dom.selectAll(textControl());
  }

  private JSObject textControl() {
    var node = node();
    if (!Dom.hasSelection(node)) {
      throw new IllegalArgumentException(element + " is not a text input or textarea");
    }
    return node;
  }

  // --- Dialogs and popovers ----------------------------------------------------------------

  /// Opens a `<dialog>` modally; a no-op when it already is. Call it from a user event handler so
  /// that focus moves into the dialog within the user's activation. Closing the dialog returns
  /// focus to the element that had it.
  public void showModal() {
    Dom.showModal(node());
  }

  /// Opens a `<dialog>` without making the rest of the page inert; a no-op when it already is.
  public void show() {
    Dom.show(node());
  }

  /// Closes a `<dialog>`; a no-op when it is closed. The browser fires its `close` event.
  public void close() {
    Dom.closeDialog(node());
  }

  /// Whether a dialog or popover is open.
  public boolean isOpen() {
    var node = node();
    return Dom.flag(node, "open") || Dom.popoverOpen(node);
  }

  /// Shows a popover; a no-op when it is open.
  public void showPopover() {
    Dom.showPopover(node(), null);
  }

  /// Hides a popover; a no-op when it is hidden.
  public void hidePopover() {
    Dom.hidePopover(node());
  }

  /// Toggles a popover and returns whether it is open afterwards.
  public boolean togglePopover() {
    return Dom.togglePopover(node());
  }

  // --- Playback ----------------------------------------------------------------------------

  /// Starts playback of an `<audio>` or `<video>`. `playing` runs once playback has started;
  /// `failed` receives the browser's reason, for example an autoplay policy rejection.
  public void play(Runnable playing, Consumer<String> failed) {
    start(handle -> {
      Dom.play(
          mediaElement(),
          () -> handle.completeUpdate(playing),
          reason -> handle.completeUpdate(() -> failed.accept(BrowserServices.text(reason))));
      // A play request cannot be withdrawn; cancelling only drops its callbacks.
      return Lifetime.NO_CLEANUP;
    });
  }

  public void pause() {
    Dom.pause(mediaElement());
  }

  public void seek(double seconds) {
    Dom.seek(mediaElement(), seconds);
  }

  public void muted(boolean muted) {
    Dom.mute(mediaElement(), muted);
  }

  public MediaState media() {
    var node = mediaElement();
    return new MediaState(
        Dom.flag(node, "paused"),
        Dom.flag(node, "ended"),
        Dom.flag(node, "muted"),
        Dom.number(node, "currentTime"),
        Dom.number(node, "duration"),
        Dom.number(node, "volume"));
  }

  private JSObject mediaElement() {
    var node = node();
    if (!Dom.isMedia(node)) {
      throw new IllegalArgumentException(element + " is not an <audio> or <video>");
    }
    return node;
  }

  // --- Fragments ---------------------------------------------------------------------------

  /// Whether the URL fragment names this committed element, including after replacing fallback
  /// content. Only the element's current id is considered.
  public boolean fragmentTarget() {
    return Dom.fragmentTarget(node());
  }

  /// Navigate to an element as a same-page link would. Use for stable, addressable items picked on
  /// a shared canvas or SVG surface. Back and Forward stay native.
  public void goToFragment() {
    Dom.goToFragment(node());
  }

  /// Return keyboard focus to the originating link when Back revisits a same-page fragment entry.
  /// Bind once in an effect to a stable region containing the links. Uses the Navigation API where
  /// available, leaves native history and scrolling intact, and skips removed or repurposed links.
  /// Focus moved elsewhere during traversal takes precedence.
  public Cancellable restoreFragmentFocus() {
    return start(_ -> Lifetime.releasing(Dom.restoreFragmentFocus(node())));
  }

  // --- Geometry and visibility -------------------------------------------------------------

  /// Measures the committed element in viewport CSS pixels.
  public Bounds bounds() {
    return measure(node());
  }

  private static Bounds measure(JSObject node) {
    var box = Dom.bounds(node);
    return new Bounds(
        Dom.number(box, "left"),
        Dom.number(box, "top"),
        Dom.number(box, "width"),
        Dom.number(box, "height"));
  }

  /// Bind an exclusive particle renderer to this committed canvas until its owner is disposed. Give
  /// the canvas an explicit CSS size and the same lifetime as the effect. The history includes the
  /// latest position. No worker is required for locally produced frames.
  public ParticlePlot particles(int history) {
    if (lifetime.ended()) {
      throw new IllegalStateException("Canvas owner disposed");
    }
    var plot = new ParticlePlot(node(), history);
    lifetime.onDispose(plot::close);
    return plot;
  }

  /// Maps viewport CSS pixels into local SVG units, including viewBox and ancestor transforms.
  /// Empty if the element has no invertible 2D screen matrix.
  public Optional<SvgPoint> svgPoint(double clientX, double clientY) {
    var point = Dom.svgPoint(node(), clientX, clientY);
    return point == null
        ? Optional.empty()
        : Optional.of(new SvgPoint(Dom.number(point, "x"), Dom.number(point, "y")));
  }

  /// Reports the initial border box and subsequent resizes of this DOM node until cancelled or
  /// disposed. Start in a keyed effect that shares the node's lifetime. A scroll or transform alone
  /// does not trigger a resize. Each notification invalidates the root.
  public Cancellable observeSize(Consumer<Bounds> changed) {
    return start(handle -> {
      var node = node();
      return Lifetime.releasing(
          Dom.observeSize(node, () -> handle.update(() -> changed.accept(measure(node)))));
    });
  }

  /// Poll immediately on entry and every period while this element intersects the viewport of a
  /// visible page. Return true from the poll to request a render. Re-entry starts a fresh interval
  /// without replaying missed ticks. Bind in an effect that owns the node.
  public Cancellable pollVisible(Duration period, BooleanSupplier changed) {
    int delay = BrowserServices.millis(period);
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
        Lifetime.releasing(
            Dom.whileVisible(node(), delay, () -> handle.run(poll), Lifetime.NO_CLEANUP)));
  }

  /// Drive a local model and draw it at the display refresh rate. See [#simulate(SimulationClock,
  /// BooleanSupplier, Consumer, DoubleConsumer)] for asynchronous work.
  public Simulation simulate(
      SimulationClock clock, Consumer<SimulationClock.Batch> advance, DoubleConsumer draw) {
    return simulate(clock, () -> true, advance, draw);
  }

  /// Drive a group of Java workers from the same clock. Build one input per batch, including a
  /// zero-step request to prepare the initial state. The receiver borrows complete results in
  /// partition order and runs only for the current generation. Resetting while a batch is busy
  /// discards that batch and prepares the latest request as soon as the workers are free. Keep the
  /// simulation and workers in the same owning effect.
  public Simulation simulate(
      SimulationClock clock,
      NumericWorkers workers,
      Function<SimulationClock.Batch, NumericFrame> input,
      BiConsumer<SimulationClock.Batch, List<NumericFrame>> receive,
      DoubleConsumer draw) {
    return simulation(
        clock,
        workers::available,
        (simulation, batch) ->
            workers.submit(
                batch.steps(),
                input.apply(batch),
                results -> {
                  if (!lifetime.ended() && batch.generation() == simulation.generation()) {
                    receive.accept(batch, results);
                  }
                  simulation.requestFrame();
                }),
        draw);
  }

  /// Bind one fixed-step simulation to a stable surface in an effect. The clock runs only while the
  /// element intersects the viewport of a visible page. Reduced motion pauses playback on startup
  /// and on preference change. The user can explicitly play again.
  ///
  /// The model first receives a reset, even when paused. Return false from `ready` while a previous
  /// batch is in flight. Call [Simulation#requestFrame()] on completion, including after discarding
  /// a late reply. The clock excludes preparation time and limits any later backlog to one batch.
  /// Each draw receives unscaled elapsed seconds, zero after a suspension or while paused. Model
  /// and draw callbacks run on preview frames and do not invalidate the tree.
  public Simulation simulate(
      SimulationClock clock,
      BooleanSupplier ready,
      Consumer<SimulationClock.Batch> advance,
      DoubleConsumer draw) {
    return simulation(clock, ready, (_, batch) -> advance.accept(batch), draw);
  }

  private Simulation simulation(
      SimulationClock clock,
      BooleanSupplier ready,
      BiConsumer<Simulation, SimulationClock.Batch> advance,
      DoubleConsumer draw) {
    var owner = new BrowserServices(lifetime);
    var slot = owner.previewFrame();
    var simulation =
        new Simulation(
            frame -> slot.submit(() -> frame.accept(System.nanoTime())),
            clock,
            !lifetime.ended() && !owner.matchesMedia(Media.MOTION_SAFE),
            ready,
            advance,
            draw);
    start(handle ->
        Lifetime.releasing(
            Dom.whileVisible(
                node(),
                0,
                () -> handle.run(() -> simulation.visible(true)),
                () ->
                    handle.run(() -> {
                      simulation.visible(false);
                      slot.cancel();
                    }))));
    owner.onDispose(() -> simulation.visible(false));
    owner.onMediaChange(Media.MOTION_SAFE, allowed -> simulation.reducedMotion(!allowed));
    return simulation;
  }

  // --- Gestures and feedback ---------------------------------------------------------------

  /// Routes subsequent events for an active pointer to this element, even outside its bounds. Call
  /// synchronously during pointer down. The browser releases on pointer up or cancellation.
  public void capturePointer(int pointerId) {
    Dom.capturePointer(node(), pointerId);
  }

  /// Releases capture early if this element still owns the pointer.
  public void releasePointer(int pointerId) {
    Dom.releasePointer(node(), pointerId);
  }

  /// Writes a finite unitless number to a dedicated preview property on a committed element. Give
  /// it a stylesheet default and consume it with [dev.nthings.tessera.css.CssNumber#property]. Keep
  /// it separate from declarative live styles. The override lasts until cleared or the node is
  /// replaced.
  public void previewNumber(CustomProperty property, double number) {
    setPreview(node(), property, number);
  }

  private static void setPreview(JSObject node, CustomProperty property, double number) {
    if (!Double.isFinite(number)) {
      throw new IllegalArgumentException("Preview number must be finite");
    }
    Dom.setStyleNumber(node, property.toCss(), number);
  }

  /// Restores the stylesheet default after a gesture completes or is cancelled.
  public void clearPreview(CustomProperty property) {
    Dom.removeStyleProperty(node(), property.toCss());
  }

  /// Holds the node now bound to this reference for one gesture. Other operations resolve a
  /// reference when called, so after a keyed replacement they reach the new node or fail. A held
  /// element always reaches the node that received the preview and the pointer. Empty when the
  /// committed tree does not bind the reference.
  public Optional<Held> hold() {
    root.requireOpen();
    root.requireOutsideExpansion();
    return Optional.ofNullable(root.find(element)).map(Held::new);
  }

  /// A node held by a gesture, even after a render replaces it. Drop it when the gesture ends.
  public static final class Held {
    private final JSObject node;

    private Held(JSObject node) {
      this.node = node;
    }

    /// As [BrowserElement#previewNumber] on this node.
    public void previewNumber(CustomProperty property, double number) {
      setPreview(node, property, number);
    }

    /// As [BrowserElement#clearPreview] on this node.
    public void clearPreview(CustomProperty property) {
      Dom.removeStyleProperty(node, property.toCss());
    }

    /// Releases capture early if this node still owns the pointer.
    public void releasePointer(int pointerId) {
      Dom.releasePointer(node, pointerId);
    }
  }

  /// Whether these CSS keyframes are running on the committed element itself, including the delay.
  /// Read in [BrowserServices#afterRender] to skip waiting when the browser started no animation.
  public boolean animating(Keyframes frames) {
    return Dom.running(node(), "animationName", frames.name());
  }

  /// Whether this exact CSS property is transitioning on the committed element itself, including
  /// the delay. Read in [BrowserServices#afterRender] to handle an unchanged value or zero
  /// duration. As with
  /// [TransitionEvent#propertyName()][dev.nthings.tessera.browser.event.TransitionEvent#propertyName()],
  /// use the longhand the browser reports.
  public boolean transitioning(Animatable property) {
    return Dom.running(node(), "transitionProperty", property.toCss());
  }
}
