package dev.nthings.tessera.browser;

import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import dev.nthings.tessera.internal.mount.MountedRoot;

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
  private final MountedRoot root;
  private final BrowserServices services;

  private BrowserRoot(String hostId, LiveComponent view, Theme theme) {
    root = new MountedRoot(hostId, theme, committed -> render(hostId, view, committed));
    services = new BrowserServices(root.lifetime());
  }

  private ViewSnapshot<LiveBehavior> render(
      String hostId, LiveComponent view, StyleSheet committed) {
    return ViewRenderer.<LiveContext, LiveBehavior>render(
        context -> LiveTree.capture(view.expand(context)),
        hostId,
        committed,
        base -> new RootContext(base, this),
        LiveBehavior::validate);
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
  /// [Theme#contrastFailures()], the check the static compiler applies. Inside a [BrowserEntry]
  /// mount, the failure is reported and the host keeps its fallback content.
  public static BrowserRoot mount(String hostId, LiveComponent view, Theme theme) {
    var failures = theme.contrastFailures();
    if (!failures.isEmpty()) {
      var report = new StringBuilder("Theme fails WCAG AA text contrast:");
      failures.forEach(failure -> report.append('\n').append(failure.format()));
      throw new IllegalArgumentException(report.toString());
    }
    var root = new BrowserRoot(hostId, view, theme);
    root.root.start();
    return root;
  }

  /// Wraps `change` so that running it applies the change and invalidates this root. The root is
  /// invalidated even when `change` throws, so whatever it changed before failing still renders.
  ///
  /// After [#close()] the wrapper does nothing. Asynchronous work wraps its completion when it
  /// starts, so a late result cannot mutate a disposed root.
  public Runnable update(Runnable change) {
    return root.update(change);
  }

  /// Browser services bound to this root. Their cleanups run when the root closes, after its
  /// effects are disposed.
  public BrowserServices services() {
    return services;
  }

  /// Requests a render. Requests before it runs coalesce into one, so a handler can change several
  /// values and stay synchronous.
  public void invalidate() {
    root.invalidate();
  }

  /// Disposes the root. Idempotent; safe to call from the root's own handlers and effects. A call
  /// during a render turn, as from an effect or a cleanup, stops the turn from starting anything
  /// more and releases the root when the turn ends; any other call releases it before returning.
  ///
  /// In order: releases each element with its effects and listeners (innermost first), closes
  /// dialogs and popovers, empties the host, disposes the root's [#services()] with the work they
  /// scheduled, and removes its styles. Application cleanup failures are collected and reported
  /// together once.
  @Override
  public void close() {
    root.close();
  }
}
