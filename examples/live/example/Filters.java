package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.label;
import static dev.nthings.tessera.core.Elements.select;
import static dev.nthings.tessera.core.Elements.strong;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.visualization.FacetMenu;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.visualization.CrossFilter;
import java.util.List;

public class Filters {
  record Request(String service, boolean failed, int millis) {}

  private final List<Request> requests = List.of(
      new Request("Stock", false, 80),
      new Request("Payment", false, 140),
      new Request("Payment", true, 920));

  private final FacetMenu<Request, String> services =
      FacetMenu.of(CrossFilter.by(Request::service), List.of("Stock", "Payment"));
  private final FacetMenu<Request, Boolean> outcomes = new FacetMenu<>(
      CrossFilter.by(Request::failed), List.of(false, true),
      failed -> failed ? "error" : "ok", failed -> failed ? "Failed" : "Succeeded");
  private CrossFilter<Request> filter = new CrossFilter<>();

  private LiveElement view() {
    var matches = filter.matches(requests);
    var counts = filter.counts(services.facet(), requests);
    var service = services.bind(select(), "All services", counts, () -> filter, next -> filter = next);
    var outcome = outcomes.bind(select(), "All outcomes", () -> filter, next -> filter = next);
    var panel = LiveElement.of(div())
        .child(LiveElement.of(label("Service ")).child(service))
        .child(LiveElement.of(label("Outcome ")).child(outcome))
        .child(strong("Matching requests " + matches.size()).ariaLive(AriaLive.POLITE));
    for (var row : matches) {
      panel.child(div(row.service() + " · " + row.millis() + " ms"));
    }
    return panel;
  }

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> view());
  }

  public static void main(String[] args) {
    var app = new Filters();
    app.filter = app.filter.where(app.outcomes.facet(), true);
    app.view().intoLiveTree();
  }
}
