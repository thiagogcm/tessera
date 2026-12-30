package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.SharedView;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.IntoElement;

public class Counter implements SharedView {
  private int count;

  @Override
  public IntoElement render(Controls controls) {
    return controls.button(Button.of("Count: " + count), () -> count++);
  }

  // Call from a Web Image with a host element already in the page.
  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, live());
  }

  public static void main(String[] args) {
    // On the JVM a page can embed this initial, disabled button in a mount.
    new Counter().fallback();
  }
}
