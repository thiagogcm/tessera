package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Media;

public class Preferences {
  private static final String DARK = "(prefers-color-scheme: dark)";
  private boolean dark;
  private boolean motionSafe;
  private boolean lockLight;

  private TagElement view() {
    // The application can override the system palette without changing the browser query.
    return Elements.div()
        .colorScheme(lockLight ? ColorScheme.LIGHT : ColorScheme.LIGHT_DARK)
        .child(Elements.p(dark ? "System prefers dark" : "System prefers light"))
        .child(Elements.p(motionSafe ? "Motion allowed" : "Motion reduced"))
        .child(Elements.button(lockLight ? "Follow system" : "Use light")
            .onClick(() -> lockLight = !lockLight));
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> {
      var root = context.root();
      return view()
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
    new Preferences().view().intoElement();
  }
}
