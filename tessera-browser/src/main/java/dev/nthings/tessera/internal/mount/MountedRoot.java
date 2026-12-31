package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.live.ViewException;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// The runtime of one mounted root: it schedules renders, commits each one into the host it owns,
/// and releases everything the host's content holds when it closes. `BrowserRoot` is its public
/// handle.
///
/// A render turn runs `render`, reconciles the DOM, then retires what the commit replaced and
/// starts what it placed. Invalidation during a turn asks for another one.
public final class MountedRoot {

  /// Render turns one browser task runs before it yields to paint.
  private static final int WORK_BUDGET = 8;

  /// Consecutive turns that each request another render before the root stops and reports a
  /// runaway.
  private static final int RUNAWAY_LIMIT = 32;

  /// A turn expands a candidate, commits it and returns to open. A close during either phase
  /// releases the root when the turn ends.
  private enum Phase {
    /// Scheduling a flush on invalidation.
    OPEN,
    /// Preparing a candidate. It cannot start work or touch the committed DOM.
    EXPANDING,
    /// Installing the tree, handing off the fallback and running effects.
    COMMITTING,
    /// Closing or closed: every resource is or is being released, and requests are ignored.
    CLOSED
  }

  private final DomReconciler renderer;
  private final JSObject hostElement;

  /// Renders one candidate, given the stylesheet of the last commit; `null` once released.
  private @Nullable Function<StyleSheet, ViewSnapshot<LiveBehavior>> render;

  private final Lifetime lifetime = new Lifetime(this);

  /// The committed render: its references resolve elements, its ids are the root's own, so only
  /// other ids are checked, and the next render reuses the rule text of its styles.
  private ViewSnapshot<LiveBehavior> committed = nothing();

  /// Tasks for after the next committed render.
  private List<Runnable> afterRender = new ArrayList<>();

  private final StyleSink styles;
  private final BasePath basePath;
  private final String hostId;
  private Phase phase = Phase.OPEN;

  /// Whether an invalidation awaits a render turn.
  private boolean dirty;

  /// The scheduled flush, or `null`.
  private @Nullable JSObject pending;

  private int selfInvalidations;

  /// Callbacks for the next animation frame, which run in one batch that renders before painting.
  private List<Runnable> frameTasks = new ArrayList<>();

  private @Nullable JSObject frameRequest;

  /// Takes ownership of the host element `hostId`, which [#start()] fills with what `render` gives.
  /// Throws IllegalStateException when the page has no such element or when another root owns it,
  /// contains it or is inside it.
  public MountedRoot(
      String hostId, Theme theme, Function<StyleSheet, ViewSnapshot<LiveBehavior>> render) {
    var host = Dom.host(hostId);
    var conflict = Dom.mountConflict(host, StyleSheet.ROOT_ATTRIBUTE);
    if (conflict != null) {
      throw new IllegalStateException(
          "Cannot mount a browser root on '"
              + hostId
              + "': the host "
              + conflict
              + ". Close that root first, or mount on a separate host outside every root.");
    }
    if (WebImageCapture.enabled()) {
      WebImageCapture.publish(Dom::source);
    }
    this.hostId = hostId;
    this.hostElement = host;
    this.render = render;
    this.basePath = new BasePath(Dom.basePath(BasePath.ATTRIBUTE));
    this.styles = new StyleSink(theme, basePath);
    this.renderer = new DomReconciler(host, this);
    Dom.attribute(host, StyleSheet.ROOT_ATTRIBUTE, "");
    Dom.attribute(host, StyleSheet.THEME_ATTRIBUTE, StyleSheet.themeKey(theme));
  }

  /// Runs the first render before it returns. A rejected one releases the host with its fallback
  /// content and throws IllegalStateException.
  public void start() {
    turn();
    if (dirty && phase == Phase.OPEN) {
      pending = Dom.defer(this::flush);
    }
  }

  /// The work of the root itself, disposed after its effects when the root closes.
  public Lifetime lifetime() {
    return lifetime;
  }

  /// Wraps `change` so that running it applies the change and invalidates this root. The root is
  /// invalidated even when `change` throws, so whatever it changed before failing still renders.
  ///
  /// After [#close()] the wrapper does nothing. Asynchronous work wraps its completion when it
  /// starts, so a late result cannot mutate a disposed root.
  public Runnable update(Runnable change) {
    return () -> {
      if (closed()) {
        return;
      }
      try {
        change.run();
      } finally {
        invalidate();
      }
    };
  }

  public String hostId() {
    return hostId;
  }

  /// The path that every URL starting at the site root gains on its way to the browser.
  public BasePath basePath() {
    return basePath;
  }

  /// The element whose content this root owns.
  public JSObject host() {
    return hostElement;
  }

  /// Whether [#close()] has started: the root renders, schedules and dispatches nothing more.
  public boolean closed() {
    return phase == Phase.CLOSED;
  }

  public void requireOpen() {
    if (closed()) {
      throw new IllegalStateException("Browser root '" + hostId + "' is closed");
    }
  }

  public void requireOutsideExpansion() {
    if (phase == Phase.EXPANDING) {
      throw new IllegalStateException(
          "Browser work during view expansion in root '"
              + hostId
              + "'. Start it in Live.effect after commit or in an event handler.");
    }
  }

  /// The committed element bound to `ref`, found within this root's host.
  public JSObject resolve(ElementRef ref) {
    requireOpen();
    requireOutsideExpansion();
    var node = find(ref);
    if (node == null) {
      throw new IllegalStateException(
          ref
              + " is not bound in the committed tree of browser root '"
              + hostId
              + "'. References resolve against the latest committed render: keep a reference"
              + " that effects, timers or request callbacks use in application state, and pass"
              + " it to the component that binds it on every render.");
    }
    return node;
  }

  /// Finds a committed reference when its target is optional.
  public @Nullable JSObject find(ElementRef ref) {
    var id = committed.references().get(ref);
    return id == null ? null : Dom.find(hostElement, id);
  }

  /// Queues `task` for after the next committed render and requests that render; returns the
  /// removal of the queued task.
  public Runnable afterRender(Runnable task) {
    afterRender.add(task);
    invalidate();
    return () -> afterRender.remove(task);
  }

  /// Runs application `work` that `what` names unless the root is closed, reporting its failure.
  public void run(String what, Runnable work) {
    if (!closed()) {
      Failures.run(what, hostId, work);
    }
  }

  /// Queues `task` for the root's next animation frame and returns its removal. Every task queued
  /// for one frame runs in one batch; a task queued while the batch runs waits for the next frame.
  public Runnable frame(Runnable task) {
    frameTasks.add(task);
    if (frameRequest == null) {
      frameRequest = Dom.frame(this::runFrame);
    }
    return () -> {
      if (frameTasks.remove(task) && frameTasks.isEmpty()) {
        frameRequest = Dom.cancel(frameRequest);
      }
    };
  }

  /// Runs the frame's tasks, then renders what they invalidated before the browser paints the
  /// frame, within the usual work budget.
  private void runFrame() {
    frameRequest = null;
    var tasks = frameTasks;
    frameTasks = new ArrayList<>();
    tasks.forEach(Runnable::run);
    // A task's invalidation scheduled a flush; this one renders before the frame paints instead.
    if (dirty && phase == Phase.OPEN) {
      pending = Dom.cancel(pending);
      flush();
    }
  }

  /// Coalesces requests into the current flush and leaves event handlers synchronous.
  public void invalidate() {
    switch (phase) {
      case CLOSED -> {}
      // The running turn counts it as a self-invalidation and renders again.
      case EXPANDING, COMMITTING -> dirty = true;
      case OPEN -> {
        dirty = true;
        selfInvalidations = 0;
        if (pending == null) {
          pending = Dom.defer(this::flush);
        }
      }
    }
  }

  private void flush() {
    pending = null;
    var turns = 0;
    while (dirty && phase == Phase.OPEN && turns < WORK_BUDGET) {
      dirty = false;
      turns++;
      turn();
      // Only the turn itself can set `dirty` while it renders.
      if (dirty) {
        selfInvalidations++;
        if (selfInvalidations >= RUNAWAY_LIMIT) {
          dirty = false;
          Dom.reportError(runawayMessage());
        }
      } else {
        selfInvalidations = 0;
      }
    }
    if (dirty && phase == Phase.OPEN) {
      // Continue in a task after the next frame, so the browser paints in between.
      pending = Dom.frame(() -> pending = Dom.defer(this::flush));
    }
  }

  /// Expands a candidate, then commits it, retires what it replaced and activates what it placed.
  ///
  /// A rejected candidate or failed render callback leaves the committed tree unchanged and permits
  /// another invalidation. The tree, its references and its ids commit together, before any
  /// application cleanup or effect runs. A root that closes meanwhile starts nothing more and is
  /// released when the turn ends. An unexpected native failure is reported and closes the root; a
  /// failure of the first commit leaves the fallback content in the host.
  private void turn() {
    var candidate = render;
    if (candidate == null) {
      return;
    }
    phase = Phase.EXPANDING;
    try {
      ViewSnapshot<LiveBehavior> snapshot;
      try {
        snapshot = candidate.apply(committed.styles());
      } catch (RuntimeException rejected) {
        reject(
            rejected instanceof ViewException
                ? String.valueOf(rejected.getMessage())
                : Failures.describe(rejected));
        return;
      }
      // Closing during expansion discards the result.
      if (closed()) {
        return;
      }
      var conflict = foreignId(snapshot.ids());
      if (conflict != null) {
        reject(
            Diagnostic.error(
                    "cross-root-id",
                    conflict,
                    "Give the element an id that is unique in the page, or bind a scoped"
                        + " ElementRef so the id is prefixed with this root's host id.",
                    Location.ROOT,
                    null)
                .format());
        return;
      }
      phase = Phase.COMMITTING;
      commit(snapshot);
    } catch (RuntimeException hostFailure) {
      phase = Phase.CLOSED;
      if (!renderer.mounted()) {
        if (hostFailure instanceof IllegalStateException failure) {
          throw failure;
        }
        throw new IllegalStateException(Failures.describe(hostFailure), hostFailure);
      }
      Failures.report("DOM commit", hostId, hostFailure);
    } finally {
      if (closed()) {
        release();
      } else {
        phase = Phase.OPEN;
      }
    }
  }

  private void commit(ViewSnapshot<LiveBehavior> snapshot) {
    var rules = snapshot.styleRules();
    styles.add(rules);
    renderer.commit(snapshot);
    committed = snapshot;
    styles.trim(rules);
    renderer.retire();
    renderer.updateWidgets();
    renderer.handOff();
    renderer.activate();
    // A task queued by one of these waits for the render it requests.
    var tasks = afterRender;
    afterRender = new ArrayList<>();
    tasks.forEach(Runnable::run);
  }

  /// Names an id among `ids` that an element outside the root's committed tree already uses, and
  /// that element's owner, or returns `null`. The host's own id is reserved, so a child claiming it
  /// is foreign. Committed ids are the root's own, so markup the host page adds later with one of
  /// them does not block renders; an id the root removed and renders again is checked again.
  private @Nullable String foreignId(Set<String> ids) {
    if (ids.contains(hostId)) {
      return "DOM id '" + hostId + "' is already used by the host element of this root";
    }
    var introduced = new StringJoiner("\n");
    for (var id : ids) {
      if (!committed.ids().contains(id)) {
        introduced.add(id);
      }
    }
    return introduced.length() == 0
        ? null
        : Dom.foreignId(hostElement, introduced.toString(), StyleSheet.ROOT_ATTRIBUTE);
  }

  /// Before a first commit only the mount caller can retry. Later rejections keep the root.
  private void reject(String details) {
    dirty = false;
    var message = Failures.inRoot("Render rejected", hostId) + ":\n" + details;
    if (!renderer.mounted()) {
      throw new IllegalStateException(message);
    }
    Dom.reportError(message);
  }

  /// The render of a root that has not committed or is closed.
  private static ViewSnapshot<LiveBehavior> nothing() {
    return new ViewSnapshot<>(List.of(), new StyleSheet(), Map.of(), Set.of());
  }

  private String runawayMessage() {
    return Failures.inRoot("Runaway invalidation", hostId)
        + ": "
        + selfInvalidations
        + " consecutive render turns requested another render";
  }

  /// Disposes the root. Idempotent; safe to call from the root's own handlers and effects. A call
  /// during a render turn, as from an effect or a cleanup, stops the turn from starting anything
  /// more and releases the root when the turn ends; any other call releases it before returning.
  ///
  /// In order: releases each element with its effects and listeners (innermost first), closes
  /// dialogs and popovers, empties the host, disposes the root's own [#lifetime()], and removes its
  /// styles. Application cleanup failures are collected and reported together once.
  public void close() {
    if (closed()) {
      return;
    }
    var rendering = phase != Phase.OPEN;
    phase = Phase.CLOSED;
    if (!rendering) {
      release();
    }
  }

  /// Releases everything a closed root owns, so a reference to the root retains nothing else.
  private void release() {
    dirty = false;
    render = null;
    pending = Dom.cancel(pending);
    committed = nothing();
    var failures = new ArrayList<RuntimeException>();
    renderer.close(failures);
    // Cancels every task still queued for a frame or a render.
    lifetime.dispose(failures);
    styles.close();
    Dom.removeAttribute(hostElement, StyleSheet.ROOT_ATTRIBUTE);
    Dom.removeAttribute(hostElement, StyleSheet.THEME_ATTRIBUTE);
    Failures.reportAll("Cleanup failed while closing", hostId, failures);
  }
}
