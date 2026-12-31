package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserStorage;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;

public class Remember {
  private static final String KEY = "example.signature";
  private String signature = "Thanks";
  private String status = "";

  private void restore(BrowserStorage.Read result) {
    switch (result) {
      case BrowserStorage.Present(var text) -> signature = text; // Empty is intentional.
      case BrowserStorage.Missing() -> signature = "Thanks";
      case BrowserStorage.Failure error -> status = "Could not read. " + error.message();
    }
  }

  private void report(BrowserStorage.Change result, String confirmation) {
    status = switch (result) {
      case BrowserStorage.Success() -> confirmation;
      case BrowserStorage.Failure error -> switch (error.reason()) {
        case DENIED -> "Access denied";
        case QUOTA -> "Storage full";
        case UNEXPECTED -> error.message();
      };
    };
  }

  private TagElement view(Runnable save, Runnable forget) {
    return Elements.div()
        .child(Elements.textarea().ariaLabel("Signature")
            .bindValue(signature, value -> {
              signature = value;
              status = "Unsaved";
            }))
        .child(Elements.button("Save").onClick(save))
        .child(Elements.button("Forget").onClick(forget))
        .child(Elements.p(status).role(Role.STATUS));
  }

  // Call from a Web Image. Each mounted editor owns its in-memory draft.
  public BrowserRoot mount(String hostId, boolean thisTabOnly) {
    return BrowserRoot.mount(hostId, context -> {
      var root = context.root();
      var services = root.services();
      var store = thisTabOnly ? services.sessionStorage() : services.localStorage();
      return view(
          () -> report(store.write(KEY, signature), "Saved"),
          () -> report(store.remove(KEY), "Removed saved signature"))
          .child(Live.effect("restore", _ -> {
            restore(store.read(KEY));
            root.invalidate();
          }));
    });
  }

  public static void main(String[] args) {
    var app = new Remember();
    app.restore(new BrowserStorage.Present(""));
    app.view(() -> {}, () -> {}).intoElement();
  }
}
