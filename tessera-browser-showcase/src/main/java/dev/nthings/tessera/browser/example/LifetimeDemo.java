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
import org.jspecify.annotations.Nullable;

/// A panel with an auto-refresh timer, a slow report request and a cancellable preview, plus a
/// toolbar root that reopens the panel after it closes. What the panel starts and stops is listed
/// in the shared [ActivityLog].
final class LifetimeDemo {
  private final ActivityLog activity;
  private final ElementRef settings = ElementRef.scoped("settings");
  private final PanelSetting title =
      new PanelSetting("Panel title", "tessera.panel.title", "Panel");
  private final PanelSetting note = new PanelSetting("Tab note", "tessera.panel.note", "");
  private String host = "lifetime";
  private int ticks;
  private boolean refreshing;
  private @Nullable BrowserServices activeRefresh;
  private int generation;
  private boolean preview;

  LifetimeDemo(ActivityLog activity) {
    this.activity = activity;
  }

  /// Mounts the panel; the toolbar also uses it to reopen the panel after it closes.
  BrowserRoot mount(String host) {
    this.host = host;
    var preferences = new PreferencePanel(activity);
    return BrowserRoot.mount(host, context -> view(context, preferences));
  }

  private void open(BrowserRoot root, BrowserServices services, PreferencePanel preferences) {
    // The root releases its own work last, so this follows what each effect reports.
    root.services().onDispose(() -> activity.record("panel closed"));
    preferences.followMotion(services);
    title.restore(services.localStorage());
    note.restore(services.sessionStorage());
    root.invalidate();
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
                    Elements.h2(title.value().isBlank() ? "Panel" : title.value()),
                    Elements.p(note.value()),
                    Elements.p().role(Role.STATUS).text("Refreshed " + ticks + " times")))
        .child(preferences.view(root))
        .children(
            Live.effect("open", services -> open(root, services, preferences)),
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
            Ui.button("Open settings", () -> root.services().element(settings).showModal()),
            LiveElement.of(
                    Elements.dialog()
                        .id(settings)
                        .ariaLabel("Panel settings")
                        .child(Elements.h2("Panel settings")))
                .children(
                    title.editor(root, root.services().localStorage(), "Across visits"),
                    note.editor(root, root.services().sessionStorage(), "Only in this tab"),
                    Ui.button("Copy settings", () -> copySettings(root.services())),
                    Ui.button("Done", () -> root.services().element(settings).close()),
                    Ui.button("Close panel", root::close)),
            Ui.button("Close", root::close));
  }

  private void refresh(BrowserServices effect, int current) {
    activeRefresh = effect;
    activity.record("auto-refresh " + current + " started");
    effect.interval(Duration.ofSeconds(1), () -> ticks++);
    effect.onDispose(() -> {
      activeRefresh = null;
      activity.record("auto-refresh " + current + " stopped");
    });
  }

  /// A running timer owns feedback about its settings. Stopping it retires that feedback.
  private void copySettings(BrowserServices panel) {
    var timer = activeRefresh;
    var owner = timer == null ? panel : timer;
    owner.copyText(
        "Auto-refresh: " + (timer == null ? "off" : "every second"),
        () -> {
          activity.record("settings copied");
          owner.element(settings).close();
        },
        reason -> activity.record("copy failed: " + reason));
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
