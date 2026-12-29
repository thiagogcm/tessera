package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.visualization.Bands;
import dev.nthings.tessera.visualization.CrossFilter;
import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.TimeHeatmap;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

public class Checkouts {
  record Checkout(String id, String service, String result, long millis) {}

  static final CrossFilter.Facet<Checkout, String> SERVICE = CrossFilter.by(Checkout::service);
  static final CrossFilter.Facet<Checkout, String> RESULT = CrossFilter.by(Checkout::result);
  static final Bands BANDS = Bands.splitAt(500);
  static final CrossFilter.Facet<Checkout, Bands.Band> LATENCY = CrossFilter.by(c -> BANDS.bandOf(c.millis()));

  public static void main(String[] args) {
    var second = List.of(
        new Checkout("A", "payment", "timeout", 730),
        new Checkout("B", "stock", "timeout", 510),
        new Checkout("C", "payment", "ok", 620));
    var requests = new TimeSeries<>(new TimeWindow(4, 6), List.of(
        new Sample<>(4, List.of(new Checkout("D", "payment", "timeout", 290))),
        new Sample<>(6, second)));

    var failures = new CrossFilter<Checkout>().where(RESULT, "timeout").where(LATENCY, BANDS.bandOf(500));
    var filter = failures.where(SERVICE, "payment");
    var matches = requests.map(filter::matches);
    var latency = matches.map(rows ->
        Distribution.of(rows.stream().mapToLong(Checkout::millis).toArray()));
    var heat = new TimeHeatmap(latency.regular(1), 400, 60, BANDS);
    var body = Elements.main(h1("Slow payment failures"));
    heat.total().percentile(95).ifPresent(ms -> body.child(p("p95 " + ms + " ms")));
    for (var sample : matches.samples()) {
      for (var checkout : sample.value()) {
        body.child(p("Checkout " + checkout.id() + " at " + sample.time() + " s"));
      }
    }

    // Menu counts keep all the other filters, so switching service remains possible.
    var range = requests.samples().stream().flatMap(s -> s.value().stream()).toList();
    var options = filter.counts(SERVICE, range);
    body.child(p("Other services · stock " + options.getOrDefault("stock", 0L)));
    var html = Compiler.forPage().compile(PageDocument.of("Payments", body)).html();
    assert html.contains("Checkout A at 6 s");
    assert html.contains("p95 730 ms");
    assert html.contains("Other services · stock 1");
    assert !html.contains("Checkout C");
    assert heat.series().at(4).isPresent();
    assert heat.series().at(5).isEmpty();
    assert filter.without(SERVICE).matches(range).size() == 2;
  }
}
