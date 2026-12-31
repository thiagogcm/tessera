package example;

import module dev.nthings.tessera.browser;

public class Counter {
  private int count;

  // A page can show the same view as the fallback of a mount. The button is disabled there.
  Content render() {
    return Button.of("Count: " + count).onClick(() -> count++);
  }

  // Call from a Web Image with a host element already in the page.
  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, _ -> render());
  }

  public static void main(String[] args) {
    new Counter().render();
  }
}
