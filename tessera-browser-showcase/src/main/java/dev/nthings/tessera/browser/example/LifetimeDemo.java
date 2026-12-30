package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import java.time.Duration;

/// A panel with an auto-refresh timer, a slow report request and a cancellable preview, plus a
/// toolbar root that reopens the panel after it closes. What the panel starts and stops is listed
/// in the shared [ActivityLog].
final class LifetimeDemo {
  private final ActivityLog activity;
  private final ElementRef settings = ElementRef.scoped("settings");
  private String host = "lifetime";
  private int ticks;
  private boolean refreshing;
  private int generation;
  private boolean preview;

  LifetimeDemo(ActivityLog activity) {
    this.activity = activity;
  }

  /// Mounts the panel; the toolbar also uses it to reopen the panel after it closes.
  BrowserRoot mount(String host) {
    var preferences = new PreferencePanel(activity);
    var mounted = BrowserRoot.mount(host, context -> view(context, preferences));
    preferences.followMotion(mounted);
    mounted.services().onDispose(() -> activity.record("panel closed"));
    this.host = host;
    return mounted;
  }

  /// Mounts the toolbar, which outlives the panel.
  BrowserRoot mountToolbar(String host) {
    return BrowserRoot.mount(
        host,
        _ ->
            LiveElement.of(Elements.nav().ariaLabel("Panel toolbar"))
                .children(Ui.button("Reopen panel", () -> mount(this.host))));
  }

  private LiveContent view(LiveContext context, PreferencePanel preferences) {
    var root = context.root();
    var current = generation;
    return LiveElement.of(
            Elements.section()
                .ariaLabel("Panel")
                .children(
                    Elements.h2().text("Panel"),
                    Elements.p().role(Role.STATUS).text("Refreshed " + ticks + " times")))
        .child(preferences.view(root))
        .children(
            refreshing
                ? Live.effect("refresh-" + current, effect -> refresh(effect, current))
                : Live.fragment(),
            preview ? Live.effect("preview", this::loadPreview) : Live.fragment(),
            Ui.button("Start auto-refresh", root.update(() -> refreshing = true)),
            Ui.button("Restart auto-refresh", root.update(() -> generation++)),
            Ui.button("Stop auto-refresh", root.update(() -> refreshing = false)),
            Ui.button("Load preview", root.update(() -> preview = true)),
            Ui.button("Cancel preview", root.update(() -> preview = false)),
            Ui.button("Load report", () -> loadReport(root)),
            Ui.button("Open settings", () -> root.services().showModal(settings)),
            LiveElement.of(
                    Elements.dialog()
                        .id(settings)
                        .ariaLabel("Panel settings")
                        .child(Elements.p().text("Settings for this panel")))
                .child(Ui.button("Close panel", root::close)),
            Ui.button("Close", root::close));
  }

  private void refresh(BrowserServices effect, int current) {
    activity.record("auto-refresh " + current + " started");
    effect.interval(Duration.ofSeconds(1), () -> ticks++);
    effect.onDispose(() -> activity.record("auto-refresh " + current + " stopped"));
  }

  /// The preview request belongs to its effect: removing the effect aborts it.
  private void loadPreview(BrowserServices effect) {
    effect.fetchText("/slow", _ -> activity.record("preview finished"));
  }

  /// The report request belongs to the panel: closing the panel aborts it.
  private void loadReport(BrowserRoot root) {
    activity.record("report requested");
    root.services().fetchText("/slow", _ -> activity.record("report finished"));
  }
}
