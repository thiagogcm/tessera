package example;

import module dev.nthings.tessera.browser;

import static dev.nthings.tessera.core.Elements.*;

public class Preferences {
  private static final String DARK = "(prefers-color-scheme: dark)";
  private boolean dark;
  private boolean motionSafe;
  private boolean lockLight;

  private TagElement view() {
    // The application can override the system palette without changing the browser query.
    return div()
        .colorScheme(lockLight ? ColorScheme.LIGHT : ColorScheme.LIGHT_DARK)
        .child(p(dark ? "System prefers dark" : "System prefers light"))
        .child(p(motionSafe ? "Motion allowed" : "Motion reduced"))
        .child(button(lockLight ? "Follow system" : "Use light")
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
