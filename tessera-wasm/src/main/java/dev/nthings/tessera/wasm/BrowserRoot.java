package dev.nthings.tessera.wasm;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.view.ViewException;
import dev.nthings.tessera.view.ViewRenderer;
import dev.nthings.tessera.view.ViewSnapshot;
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
/// [Host#frame(Runnable)] callback renders before that frame paints.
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
/// the host's top keeps the first fallback element with an id in view at the same offset. Style
/// rules are shared with other roots through one document stylesheet and released when no committed
/// tree uses them.
public final class BrowserRoot implements AutoCloseable {

  /// Scheduling limits for one mounted root: `workBudget` render turns run in one browser task
  /// before yielding to paint, and after `runawayLimit` consecutive turns that each request another
  /// render, the root stops and reports a runaway. Both must be positive, or the constructor throws
  /// IllegalArgumentException.
  public record Scheduling(int workBudget, int runawayLimit) {
    /// Eight turns per task, runaway after 32 self-requested turns.
    public static final Scheduling DEFAULT = new Scheduling(8, 32);

    public Scheduling {
      if (workBudget < 1) {
        throw new IllegalArgumentException("workBudget must be positive");
      }
      if (runawayLimit < 1) {
        throw new IllegalArgumentException("runawayLimit must be positive");
      }
    }
  }

  /// The root's lifecycle. A render turn moves an open root to rendering and back; [#close()] moves
  /// either to closed, and a turn it interrupts settles at its next phase boundary.
  private enum Phase {
    /// Showing the committed tree, or the fallback content, and scheduling a flush on invalidation.
    OPEN,
    /// Running a render turn, which renders again when invalidated.
    RENDERING,
    /// Closing or closed: every resource is or is being released, and requests are ignored.
    CLOSED
  }

  private final DomReconciler renderer;
  private final JSObject hostElement;
  private @Nullable LiveComponent view;
  private final LifetimeScope lifetime = new LifetimeScope();
  private final Host services;
  private Map<ElementRef, String> committedReferences = Map.of();

  /// The DOM ids of the committed tree, which the root owns; only other ids are checked.
  private Set<String> committedIds = Set.of();

  private final List<Runnable> afterRender = new ArrayList<>();
  private final StyleSink.Root styles;
  private final String hostId;
  private final Scheduling scheduling;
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

  /// The batch [#runFrame] is running, swapped with [#frameTasks] so batches allocate nothing.
  private List<Runnable> runningFrameTasks = new ArrayList<>();

  private @Nullable JSObject frameRequest;

  private BrowserRoot(String hostId, Theme theme, Scheduling scheduling, LiveComponent view) {
    this.hostId = hostId;
    this.styles = StyleSink.shared().root(theme);
    this.scheduling = scheduling;
    this.hostElement = Dom.host(hostId);
    this.renderer = new DomReconciler(hostElement, hostId, this::invalidate, () -> !closed());
    this.view = view;
    this.services = new Host(this, lifetime);
  }

  /// Mounts with [MountOptions#DEFAULT].
  ///
  /// The view receives a [LiveContext] whose [LiveContext#root()] is this root.
  public static BrowserRoot mount(String hostId, LiveComponent view) {
    return mount(hostId, view, MountOptions.DEFAULT);
  }

  /// Mounts with `options`. The view receives a [LiveContext] whose [LiveContext#root()] is this
  /// root, and returns live content; wrap portable content with [LiveContent#of].
  ///
  /// The first render runs synchronously. A rejected candidate keeps the host's fallback content,
  /// and a later invalidation retries. Other roots mount independently.
  public static BrowserRoot mount(String hostId, LiveComponent view, MountOptions options) {
    var root = new BrowserRoot(hostId, options.theme(), options.scheduling(), view);
    var conflict = Dom.mountConflict(root.hostElement, StyleSheet.ROOT_ATTRIBUTE);
    if (conflict != null) {
      throw new IllegalStateException(
          "Cannot mount a browser root on '"
              + hostId
              + "': the host "
              + conflict
              + ". Close that root first, or mount on a separate host outside every root.");
    }
    Dom.attribute(root.hostElement, StyleSheet.ROOT_ATTRIBUTE, "");
    Dom.attribute(
        root.hostElement, StyleSheet.THEME_ATTRIBUTE, StyleSheet.themeKey(options.theme()));
    root.styles.mount();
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

  /// Cleanups registered here run when the root closes, after its effects are disposed.
  public Lifetime lifetime() {
    return lifetime;
  }

  /// Browser services bound to this root's lifetime.
  public Host host() {
    return services;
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

  /// The committed element bound to `ref`, found within this root's host.
  JSObject resolve(ElementRef ref) {
    requireOpen();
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

  /// Runs a scheduled task outside a render, reporting its failure, then optionally invalidates.
  void runScheduled(Runnable work, boolean invalidate) {
    Failures.run("Scheduled task", hostId, work);
    if (invalidate) {
      invalidate();
    }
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
        frameRequest = cancel(frameRequest);
      }
    };
  }

  /// Runs the frame's tasks, then renders what they invalidated before the browser paints the
  /// frame, within the usual work budget.
  private void runFrame() {
    frameRequest = null;
    var tasks = frameTasks;
    frameTasks = runningFrameTasks;
    runningFrameTasks = tasks;
    try {
      for (var index = 0; index < tasks.size() && !closed(); index++) {
        tasks.get(index).run();
      }
    } finally {
      tasks.clear();
    }
    // A task's invalidation scheduled a flush; this one renders before the frame paints instead.
    if (dirty && phase == Phase.OPEN) {
      pending = cancel(pending);
      flush();
    }
  }

  /// Coalesces requests into the current flush and leaves event handlers synchronous.
  public void invalidate() {
    switch (phase) {
      case CLOSED -> {}
      // The running turn counts it as a self-invalidation and renders again.
      case RENDERING -> dirty = true;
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
    while (dirty && phase == Phase.OPEN && turns < scheduling.workBudget()) {
      dirty = false;
      turns++;
      turn();
      // Only the turn itself can set `dirty` while it renders.
      if (dirty) {
        selfInvalidations++;
        if (selfInvalidations >= scheduling.runawayLimit()) {
          dirty = false;
          Dom.reportError(runawayMessage());
        }
      } else {
        selfInvalidations = 0;
      }
    }
    if (dirty && phase == Phase.OPEN) {
      pending = Dom.paint(this::flush);
    }
  }

  /// Expands a candidate, then applies, publishes, retires and activates it in phases.
  ///
  /// A rejected candidate or failed render callback leaves the committed tree unchanged and permits
  /// another invalidation. The candidate publishes at one boundary: its tree, references and IDs
  /// install together, obsolete resources release with their cleanups, and new effects start only
  /// while the root remains open. Closure requested at any boundary settles there: nothing
  /// publishes or starts afterwards. An unexpected native failure closes the root and is reported;
  /// a failure before the first publication leaves the fallback content in the host.
  private void turn() {
    var content = view;
    if (content == null) {
      return;
    }
    phase = Phase.RENDERING;
    try {
      ViewSnapshot<LiveBehavior> snapshot;
      try {
        snapshot =
            ViewRenderer.render(
                context -> LiveTree.capture(content.expand((LiveContext) context)),
                hostId,
                renderedStyles,
                base -> new RootContext(base, this),
                LiveBehavior::validate);
      } catch (RuntimeException rejected) {
        reject(
            rejected instanceof ViewException
                ? String.valueOf(rejected.getMessage())
                : Failures.describe(rejected));
        return;
      }
      renderedStyles = snapshot.styles();
      // Closing during expansion discards the result: nothing publishes afterwards.
      if (closed()) {
        return;
      }
      var foreign = foreignId(snapshot.ids());
      if (foreign != null) {
        var owner = foreign.split("\n", 2);
        reject(
            new Diagnostic(
                    "cross-root-id",
                    "DOM id '" + owner[0] + "' is already used by " + owner[1],
                    "Give the element an id that is unique in the page, or bind a scoped"
                        + " ElementRef so the id is prefixed with this root's host id.",
                    Location.ROOT)
                .format());
        return;
      }
      try {
        styles.update(
            snapshot.styleRules(),
            () -> {
              var commit = renderer.apply(snapshot);
              renderer.publish(commit);
              committedReferences = snapshot.references();
              committedIds = snapshot.ids();
            });
        renderer.retire();
        renderer.updateWidgets(this);
        renderer.handOff();
        renderer.activate();
        runAfterRender();
      } catch (ClosedRoot _) {
        return;
      } catch (RuntimeException hostFailure) {
        close();
        Failures.report("DOM commit", hostId, hostFailure);
        return;
      }
    } finally {
      if (!closed()) {
        phase = Phase.OPEN;
      }
    }
  }

  /// Runs queued after-render work while the root stays open. A task that closes the root stops the
  /// rest of the batch, and a failing task is reported without affecting the root.
  private void runAfterRender() {
    while (!closed() && !afterRender.isEmpty()) {
      var task = afterRender.remove(0);
      Failures.run("After-render task", hostId, task);
    }
  }

  /// The first of `ids` an element outside the root's committed tree already uses, followed by a
  /// newline and that element's owner, or `null`. The host's own id is reserved, so a child
  /// claiming it is foreign. Committed ids are the root's own, so markup the host page adds later
  /// with one of them does not block renders; an id the root removed and renders again is checked
  /// again.
  private @Nullable String foreignId(Set<String> ids) {
    if (ids.contains(hostId)) {
      return hostId + "\n" + "the host element of this root";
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

  /// Rejects the candidate: the committed tree is unchanged and a later invalidation retries.
  private void reject(String details) {
    dirty = false;
    Dom.reportError(
        Failures.inRoot("Render rejected", hostId)
            + "; the committed view is unchanged:\n"
            + details);
  }

  /// Cancels a scheduled flush or frame request, if any; returns `null` to clear its field.
  private static @Nullable JSObject cancel(@Nullable JSObject scheduled) {
    if (scheduled != null) {
      Dom.release(scheduled);
    }
    return null;
  }

  private String runawayMessage() {
    return Failures.inRoot("Runaway invalidation", hostId)
        + ": "
        + selfInvalidations
        + " consecutive render turns requested another render";
  }

  /// Disposes the root. Idempotent; safe to call from the root's own handlers and effects.
  ///
  /// In order: cancels scheduled work, releases listeners, disposes effects (innermost first),
  /// closes dialogs and popovers, empties the host, and disposes the root [#lifetime()]. Disposal
  /// cancels tasks and requests and releases styles. The view callback is dropped. Application
  /// cleanup failures are collected and reported together once.
  @Override
  public void close() {
    if (closed()) {
      return;
    }
    phase = Phase.CLOSED;
    dirty = false;
    view = null;
    var failures = new ArrayList<RuntimeException>();
    pending = cancel(pending);
    frameRequest = cancel(frameRequest);
    frameTasks.clear();
    committedReferences = Map.of();
    committedIds = Set.of();
    renderedStyles = new StyleSheet();
    afterRender.clear();
    renderer.close(failures);
    lifetime.dispose(failures);
    styles.close();
    Dom.removeAttribute(hostElement, StyleSheet.ROOT_ATTRIBUTE);
    Dom.removeAttribute(hostElement, StyleSheet.THEME_ATTRIBUTE);
    Failures.reportAll("Cleanup failed while closing browser root '" + hostId + "'", failures);
  }
}
