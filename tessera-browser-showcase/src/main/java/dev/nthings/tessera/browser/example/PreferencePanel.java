package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Cancellable;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Media;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/// A slide preview follows motion for the panel's lifetime. The color reading can be frozen or
/// switched to another query without stopping the preview.
final class PreferencePanel {
  private static final String DARK = "(prefers-color-scheme: dark)";
  private final ActivityLog activity;
  private boolean motionSafe;
  private int slide = 1;
  private @Nullable Cancellable pending;
  private boolean forced;
  private String reading = "";
  private @Nullable Cancellable subscription;
  private int revision;

  PreferencePanel(ActivityLog activity) {
    this.activity = activity;
  }

  void followMotion(BrowserRoot root) {
    var services = root.services();
    motionSafe = services.matchesMedia(Media.MOTION_SAFE);
    services.onMediaChange(
        Media.MOTION_SAFE,
        safe -> {
          motionSafe = safe;
          activity.record(motionLabel());
          if (!safe && pending != null) {
            pending.cancel();
            advance();
          }
        });
    root.invalidate();
  }

  private String motionLabel() {
    return motionSafe ? "Motion allowed" : "Motion reduced";
  }

  private void advance() {
    pending = null;
    slide++;
    activity.record("Slide " + slide);
  }

  private void next(BrowserServices services) {
    if (!motionSafe) {
      advance();
    } else if (pending == null) {
      pending = services.timeout(Duration.ofSeconds(3), this::advance);
    }
  }

  LiveContent view(BrowserRoot root) {
    var showForced = forced;
    return LiveElement.of(
            Elements.section(
                Elements.h3("Display preferences"),
                Elements.p(motionLabel()),
                Elements.p(pending == null ? "Slide " + slide : "Advancing soon"),
                Elements.p(reading)))
        .children(
            Ui.button("Next slide", root.update(() -> next(root.services()))),
            Ui.checkbox("Track forced colors", forced, value -> forced = value),
            Live.effect(
                "palette-" + showForced + "-" + revision,
                effect -> watch(effect, root, showForced)),
            Ui.button(
                subscription == null ? "Resume reading" : "Freeze reading",
                root.update(this::toggleReading)));
  }

  private void toggleReading() {
    if (subscription == null) {
      revision++;
    } else {
      subscription.cancel();
      subscription = null;
    }
  }

  private void watch(BrowserServices effect, BrowserRoot root, boolean showForced) {
    var label = showForced ? "Forced colors" : "System dark mode";
    var query = showForced ? Media.FORCED_COLORS.query() : DARK;
    reading = label + (effect.matchesMedia(query) ? " on" : " off");
    subscription =
        effect.onMediaChange(
            query,
            matches -> {
              reading = label + (matches ? " on" : " off");
              activity.record(reading);
            });
    root.invalidate();
  }
}
