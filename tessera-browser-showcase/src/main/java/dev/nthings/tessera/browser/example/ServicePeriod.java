package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.*;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.TimeSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.OptionalLong;

/// One summary per filtered period. The selected period shares its population with the heatmap.
record ServicePeriod(TimeWindow window, int reported, long requests, int errors, OptionalLong p95) {
  static ServicePeriod of(TimeSeries<Report> data) {
    return of(
        data, Distribution.combine(data.samples().stream().map(s -> s.value().latency()).toList()));
  }

  static ServicePeriod of(TimeSeries<Report> data, Distribution total) {
    int errors = data.samples().stream().mapToInt(s -> s.value().failed()).sum();
    return new ServicePeriod(
        data.window(), data.samples().size(), total.size(), errors, total.percentile(95));
  }

  private TagElement header(String prefix) {
    return row()
        .child(strong(prefix + clock(window.start()) + " – " + clock(window.end())))
        .child(
            small(reported + " of " + (window.duration() + 1) + " seconds reported")
                .textColor(DIM));
  }

  TagElement totals() {
    var summary = header("").role(Role.GROUP).ariaLabel("Selected interval");
    if (reported > 0) {
      summary.child(
          strong(requests + " requests · " + errors + (errors == 1 ? " error" : " errors")));
    }
    return summary;
  }

  private TagElement values(String name) {
    return tr(
        heading(name),
        td(reported > 0 ? Long.toString(requests) : "—"),
        td(reported > 0 ? Integer.toString(errors) : "—"),
        td(p95.isPresent() ? Long.toString(p95.orElseThrow()) : "—"));
  }

  // Only fully observed periods support deltas. With zero matches the count is known but p95 is
  // not.
  TagElement compare(ServicePeriod previous) {
    long expected = window.duration() + 1;
    boolean complete = reported == expected && previous.reported == expected;
    boolean latency = p95.isPresent() && previous.p95.isPresent();
    var change =
        tr(
            heading("Change"),
            td(complete ? signed(requests - previous.requests) : "—"),
            td(complete ? signed(errors - previous.errors) : "—"),
            td(complete && latency ? signed(p95.orElseThrow() - previous.p95.orElseThrow()) : "—"));
    var table =
        table(
                thead(
                    tr(
                        th("Period").textAlign(TextAlign.START),
                        th("Requests"),
                        th("Errors"),
                        th("p95 (ms)"))),
                tbody(
                    values("Selected").textColor(MINT),
                    previous.values("Previous").textColor(VIOLET),
                    change))
            .ariaLabel("Period comparison")
            .textAlign(TextAlign.END)
            .fontSize(px(13))
            .inlineSize(pct(100));
    var card = box(previous.header("Previous · ").textColor(VIOLET)).grid().gap(px(8)).child(table);
    if (!complete) {
      card.child(
          small("Missing reports. Counts cover observed seconds only. Change unavailable.")
              .textColor(GOLD));
    } else if (!latency) {
      card.child(small("A period with no matching requests has no p95.").textColor(DIM));
    }
    return card;
  }

  private static TagElement heading(String name) {
    return th(name).attr("scope", "row").textAlign(TextAlign.START);
  }

  private static String signed(long delta) {
    return (delta > 0 ? "+" : "") + delta;
  }
}
