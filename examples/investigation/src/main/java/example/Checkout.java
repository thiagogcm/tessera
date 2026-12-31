package example;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.browser.BrowserEntry;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Effect;
import dev.nthings.tessera.browser.FetchResult;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.visualization.LinearScale;
import dev.nthings.tessera.visualization.SeriesMetric;
import dev.nthings.tessera.visualization.SeriesPlot;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
