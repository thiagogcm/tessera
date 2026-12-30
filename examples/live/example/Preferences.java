package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Media;

public class Preferences {
  private static final String DARK = "(prefers-color-scheme: dark)";
  private boolean dark;
  private boolean motionSafe;
  private boolean lockLight;

  private LiveElement view(Runnable toggle) {
    // The application can override the system palette without changing the browser query.
    return LiveElement.of(Elements.div()
            .colorScheme(lockLight ? ColorScheme.LIGHT : ColorScheme.LIGHT_DARK))
        .child(Elements.p(dark ? "System prefers dark" : "System prefers light"))
        .child(Elements.p(motionSafe ? "Motion allowed" : "Motion reduced"))
        .child(LiveElement.of(Elements.button(lockLight ? "Follow system" : "Use light"))
            .onClick(toggle));
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> {
      var root = context.root();
      return view(root.update(() -> lockLight = !lockLight))
          .child(Live.effect("preferences", services -> {
            dark = services.matchesMedia(DARK);
            motionSafe = services.matchesMedia(Media.MOTION_SAFE);
            root.invalidate(); // Show the initial values read after mount.
            services.onMediaChange(DARK, matches -> dark = matches);
            services.onMediaChange(Media.MOTION_SAFE, matches -> motionSafe = matches);
          }));
    });
  }

  public static void main(String[] args) {
    var example = new Preferences();
    example.view(() -> example.lockLight = true).intoLiveTree();
    assert !example.lockLight;
  }
}
