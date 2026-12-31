package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.live.ViewException;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Experimental native DOM mount for shared Java components.
///
/// Invalidation reconciles compatible native nodes by sibling key, or by kind among unkeyed
/// siblings (tag name, or component type for a component's DOM range). Each flush renders a bounded
/// number of turns, coalesces pending invalidations and yields a paint opportunity between batches.
/// Repeated self-invalidation stops with a reported diagnostic. Invalidation from a
/// [BrowserServices#frame(Runnable)] callback renders before that frame paints.
///
/// Generated and [dev.nthings.tessera.core.ElementRef#scoped] ids are prefixed with the host id, so
/// roots on one page never collide. The host's own id is reserved: a child claiming it rejects the
/// render. An id the render introduces, one the root's last commit did not render, that another
/// root or the host page already uses rejects the render (`cross-root-id`); ids the root has
/// committed are its own and are not checked again.
///
/// The root owns its host element: it marks it for embedded styles, replaces fallback content on
/// the first successful render and empties it on [#close()]. The committed tree takes over from
/// fallback elements with the same ids: controls keep what the user changed in properties their
/// bindings leave to the browser, focus moves to the committed element, and a window scrolled past
/// the host's top keeps the first fallback element with an id in view at the same offset. Its
/// styles live in a document stylesheet of its own.
public final class BrowserRoot implements AutoCloseable {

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
  private @Nullable LiveComponent view;
  private final BrowserServices services = new BrowserServices(this);
  private Map<ElementRef, String> committedReferences = Map.of();

  /// The DOM ids of the committed tree, which the root owns; only other ids are checked.
  private Set<String> committedIds = Set.of();

  /// Tasks for after the next committed render.
  private List<Runnable> afterRender = new ArrayList<>();

  private final StyleSink styles;
  private final String hostId;
  private Phase phase = Phase.OPEN;

  /// Whether an invalidation awaits a render turn.
  private boolean dirty;

  /// The scheduled flush, or `null`.
  private @Nullable JSObject pending;

  private int selfInvalidations;

  /// The stylesheet of the latest rendered turn, whose rule text the next turn reuses.
  private StyleSheet renderedStyles = new StyleSheet();

  /// Callbacks for the next animation frame, which run in one batch that renders before painting.
  private List<Runnable> frameTasks = new ArrayList<>();

  private @Nullable JSObject frameRequest;

  private BrowserRoot(String hostId, JSObject hostElement, LiveComponent view, Theme theme) {
    if (WebImageCapture.enabled()) {
      WebImageCapture.publish(Dom::source);
    }
    this.hostId = hostId;
    this.hostElement = hostElement;
    this.view = view;
    this.styles = new StyleSink(theme);
    this.renderer = new DomReconciler(hostElement, this);
    Dom.attribute(hostElement, StyleSheet.ROOT_ATTRIBUTE, "");
    Dom.attribute(hostElement, StyleSheet.THEME_ATTRIBUTE, StyleSheet.themeKey(theme));
  }

  /// Mounts with [Theme#defaults()].
  ///
  /// The view receives a [LiveContext] whose [LiveContext#root()] is this root.
  public static BrowserRoot mount(String hostId, LiveComponent view) {
    return mount(hostId, view, Theme.defaults());
  }

  /// Mounts with the token values of `theme`. The view receives a [LiveContext] whose
  /// [LiveContext#root()] is this root, and returns live content; wrap portable content with
  /// [LiveContent#of].
  ///
  /// The first render runs synchronously. A rejected first render releases the host, preserves its
  /// fallback and throws. A later rejection preserves the working root and its last commit.
  ///
  /// Throws IllegalArgumentException, listing the `theme-contrast` diagnostics, if `theme` fails
  /// [ThemeContrast#check(Theme)], the check the static compiler applies. Inside a [BrowserEntry]
  /// mount, the failure is reported and the host keeps its fallback content.
  public static BrowserRoot mount(String hostId, LiveComponent view, Theme theme) {
    var failures = ThemeContrast.check(theme);
    if (!failures.isEmpty()) {
      var report = new StringBuilder("Theme fails WCAG AA text contrast:");
      failures.forEach(failure -> report.append('\n').append(failure.format()));
      throw new IllegalArgumentException(report.toString());
    }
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
    var root = new BrowserRoot(hostId, host, view, theme);
    root.turn();
    if (root.dirty && root.phase == Phase.OPEN) {
      root.pending = Dom.defer(root::flush);
    }
    return root;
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

  /// Browser services bound to this root. Their cleanups run when the root closes, after its
  /// effects are disposed.
  public BrowserServices services() {
    return services;
  }

  String hostId() {
    return hostId;
  }

  /// The element whose content this root owns.
  JSObject host() {
    return hostElement;
  }

  /// Whether [#close()] has started: the root renders, schedules and dispatches nothing more.
  boolean closed() {
    return phase == Phase.CLOSED;
  }

  void requireOpen() {
    if (closed()) {
      throw new IllegalStateException("Browser root '" + hostId + "' is closed");
    }
  }

  void requireOutsideExpansion() {
    if (phase == Phase.EXPANDING) {
      throw new IllegalStateException(
          "Browser work during view expansion in root '"
              + hostId
              + "'. Start it in Live.effect after commit or in an event handler.");
    }
  }

  /// The committed element bound to `ref`, found within this root's host.
  JSObject resolve(ElementRef ref) {
    requireOpen();
    requireOutsideExpansion();
    var node = findReference(ref);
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
  @Nullable JSObject findReference(ElementRef ref) {
    var id = committedReferences.get(ref);
    return id == null ? null : Dom.find(hostElement, id);
  }

  /// Queues `task` for after the next committed render and requests that render; returns the
  /// removal of the queued task.
  Runnable afterRender(Runnable task) {
    afterRender.add(task);
    invalidate();
    return () -> afterRender.remove(task);
  }

  /// Runs application `work` that `what` names unless the root is closed, reporting its failure.
  void run(String what, Runnable work) {
    if (!closed()) {
      Failures.run(what, hostId, work);
    }
  }

  /// Queues `task` for the root's next animation frame and returns its removal. Every task queued
  /// for one frame runs in one batch; a task queued while the batch runs waits for the next frame.
  Runnable frame(Runnable task) {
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
    var content = view;
    if (content == null) {
      return;
    }
    phase = Phase.EXPANDING;
    try {
      ViewSnapshot<LiveBehavior> snapshot;
      try {
        snapshot =
            ViewRenderer.<LiveContext, LiveBehavior>render(
                context -> LiveTree.capture(content.expand(context)),
                hostId,
                renderedStyles,
                base -> new RootContext(base, this),
                LiveBehavior::validate,
                ThemeContrast::check);
      } catch (RuntimeException rejected) {
        reject(
            rejected instanceof ViewException
                ? String.valueOf(rejected.getMessage())
                : Failures.describe(rejected));
        return;
      }
      renderedStyles = snapshot.styles();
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
    committedReferences = snapshot.references();
    committedIds = snapshot.ids();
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
      if (!committedIds.contains(id)) {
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
  /// In order: cancels scheduled work, releases listeners, disposes effects (innermost first),
  /// closes dialogs and popovers, empties the host, runs the cleanups of the root's [#services()]
  /// and removes its styles. Application cleanup failures are collected and reported together once.
  @Override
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
    view = null;
    pending = Dom.cancel(pending);
    committedReferences = Map.of();
    committedIds = Set.of();
    renderedStyles = new StyleSheet();
    var failures = new ArrayList<RuntimeException>();
    renderer.close(failures);
    // Cancels every task still queued for a frame or a render.
    services.dispose(failures);
    styles.close();
    Dom.removeAttribute(hostElement, StyleSheet.ROOT_ATTRIBUTE);
    Dom.removeAttribute(hostElement, StyleSheet.THEME_ATTRIBUTE);
    Failures.reportAll("Cleanup failed while closing browser root '" + hostId + "'", failures);
  }
}
