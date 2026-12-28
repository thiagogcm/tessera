package example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.components.Button;

public class Counter {
  private int count;

  private LiveElement view(Runnable increment) {
    return LiveElement.of(Button.of("Count: " + count)).onClick(increment);
  }

  // Call from a Web Image with a host element already in the page.
  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> view(context.root().update(() -> count++)));
  }

  public static void main(String[] args) {
    var counter = new Counter();
    var tree = counter.view(() -> counter.count++).intoLiveTree();
    assert tree != null;
    assert counter.count == 0;
  }
}
