package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserEntry;
import java.util.Map;

/// The showcase's main entry point, with every view the published pages mount.
public final class WebImageDemo {

  private WebImageDemo() {}

  /// Mounts the hosts the page declares for this entry; see [BrowserEntry].
  public static void main(String[] args) {
    var activity = new ActivityLog();
    var lifetime = new LifetimeDemo(activity);
    BrowserEntry.start(
        args,
        Map.ofEntries(
            Map.entry("app", HomeDemo::mount),
            Map.entry("notes", HomeDemo::mountNotes),
            Map.entry("forms", ControlledFormDemo::mount),
            Map.entry("defaults", DefaultsDemo::mount),
            Map.entry("shipping", ShippingDemo::mount),
            Map.entry("lists", KeyedListDemo::mount),
            Map.entry("tables", TableDemo::mount),
            Map.entry("tabs", TabsDemo::mount),
            Map.entry("dialogs", DialogDemo::mount),
            Map.entry("compose", ComposeDemo::mount),
            Map.entry("search", SearchDemo::mount),
            Map.entry("monitor", ServiceDemo::mount),
            Map.entry("build", BuildDemo::mount),
            Map.entry("orbits", OrbitDemo::mount),
            Map.entry("waterfall", WaterfallDemo::mount),
            Map.entry("events", EventsDemo::mount),
            Map.entry("services", ServicesDemo::mount),
            Map.entry("queue", QueueDemo::mount),
            Map.entry("controls", ControlsDemo::mount),
            Map.entry("threads", ThreadsDemo::mount),
            Map.entry("workers", WorkerDemo::mount),
            Map.entry("savings", SavingsDemo::mount),
            Map.entry("activity", activity::mount),
            Map.entry("lifetime", lifetime::mount),
            Map.entry("toolbar", lifetime::mountToolbar),
            Map.entry("handoff", HandoffDemo::mount)));
  }
}
