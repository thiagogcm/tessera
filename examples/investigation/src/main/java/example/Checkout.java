package example;

import module java.base;
import module dev.nthings.tessera.browser;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.visualization.TimeSeries.Sample;

public final class Checkout {
  static final String DATA = "/readings.txt";
  private static final ElementRef REFRESH = ElementRef.scoped("refresh");
  private final Effect.Resource<BrowserServices.Latest> requests = Effect.resource(this::start);
  private List<Sample<Integer>> readings = parse("48 53 49 62 56 51 58");
  private String message = "Sample readings";
  private boolean retry;

  public static void main(String[] args) {
    BrowserEntry.start(args, Map.of("latency", host -> {
      var view = new Checkout();
      return BrowserRoot.mount(host,
          _ -> fragment(view.render(), Live.effect("readings", view.requests)));
    }));
  }

  Content render() {
    var series = new TimeSeries<>(new TimeWindow(0, 6), readings).regular(1);
    var plot = new SeriesPlot<>(series, new LinearScale(0, 160), 640, 200);
    var metric = new SeriesMetric<Integer>(ms -> ms, ms -> (int) ms + " ms");
    var chart = plot.chart("Checkout latency", srgb(0xcad5df),
        series.window().ticks(3, minute -> minute + " min"),
        plot.scale().ticks(4, ms -> (int) ms + " ms"));
    chart.line(metric.trace("Latency", srgb(0x08766b)));

    var values = ol();
    for (var point : readings) {
      values.child(li("Minute " + point.time() + " · " + metric.reading(point.value())));
    }
    return section(
        p(message).role(Role.STATUS),
        chart.layout(),
        details(summary("All readings"), values),
        Live.when(
            () -> Documents.wasmStart("Load latest readings").id(REFRESH),
            _ -> button(retry ? "Retry" : "Refresh").id(REFRESH)
                .onClick(() -> load(requests.get()))))
        .grid().gap(rem(1)).mt(rem(2));
  }

  private BrowserServices.Latest start(BrowserServices services) {
    var latest = services.latest();
    load(latest);
    return latest;
  }

  private void load(BrowserServices.Latest latest) {
    latest.replace(owner -> owner.fetchText(DATA, result -> {
      if (result instanceof FetchResult.Ok(var text)) {
        try {
          readings = parse(text);
          message = "Latest readings";
          retry = false;
          return;
        } catch (IllegalArgumentException invalid) {
          message = "Expected seven readings between 0 and 160 ms.";
        }
      } else {
        message = "Could not load readings.";
      }
      retry = true;
    }));
  }

  private static List<Sample<Integer>> parse(String text) {
    var samples = new ArrayList<Sample<Integer>>();
    for (var word : text.strip().split("\\s+")) {
      int ms = Integer.parseInt(word);
      if (ms < 0 || ms > 160) throw new IllegalArgumentException();
      samples.add(new Sample<>(samples.size(), ms));
    }
    if (samples.size() != 7) throw new IllegalArgumentException();
    return samples;
  }
}
