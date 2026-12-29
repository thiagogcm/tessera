package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// One tab stop in a native table, in the same second as the charts. The header buttons follow the
/// order on screen (newest first), including across gaps in the feed.
final class ServiceSamples {
  private final ElementRef disclosure = ElementRef.scoped("samples");
  private boolean expanded;
  private @Nullable ServiceChart rendered;
  private long entryTime;
  private @Nullable LiveContent rows;

  LiveContent render(
      BrowserRoot root,
      ServiceChart chart,
      SeriesView<Report> view,
      TimeCursor cursor,
      ServiceInspector inspector) {
    var details =
        LiveElement.of(chart.observations().id(disclosure))
            .on(
                Events.TOGGLE,
                _ ->
                    root.update(
                            () -> {
                              expanded = root.services().open(disclosure);
                              if (expanded) {
                                view.pause();
                              }
                            })
                        .run());
    if (!expanded) {
      rows = null;
      rendered = null;
      return details;
    }
    var data = chart.traffic.plot().series();
    long time = cursor.position(data).or(data::latest).map(Sample::time).orElse(0L);
    if (rows == null || rendered != chart || entryTime != time) {
      rendered = chart;
      entryTime = time;
      rows = table(root, chart, time, cursor, inspector);
    }
    return details.child(rows);
  }

  private static LiveContent table(
      BrowserRoot root,
      ServiceChart chart,
      long entry,
      TimeCursor cursor,
      ServiceInspector inspector) {
    var data = chart.traffic.plot().series();
    var refs = new HashMap<Long, ElementRef>();
    var hint = ElementRef.scoped("sample-keys");
    return Live.compose(at ->
        fragment(
            small(
                    "Use Up and Down to move through reported seconds, Home and End to jump to the first or last row, and Enter to inspect.")
                .id(hint),
            chart.samples(
                Optional.of(hint),
                sample -> {
                  long time = sample.time();
                  var ref = ElementRef.scoped("sample-" + time);
                  refs.put(time, ref);
                  var button =
                      ServiceDemo.linkButton(text(clock(time)))
                          .id(ref)
                          .tabIndex(time == entry ? 0 : -1)
                          .ariaLabel(
                              "Inspect " + ServiceChart.describe(sample) + chart.context(time));
                  return at.place(
                      inspector
                          .trigger(root, button, sample, "", "")
                          .on(Events.FOCUS, _ -> root.update(() -> cursor.seek(time)).run())
                          .on(
                              Events.KEYDOWN,
                              event -> {
                                if (event.composing()
                                    || event.ctrlKey()
                                    || event.metaKey()
                                    || event.altKey()) {
                                  return;
                                }
                                var target =
                                    switch (event.key()) {
                                      case "ArrowUp" -> data.step(time, 1);
                                      case "ArrowDown" -> data.step(time, -1);
                                      case "Home" -> data.latest();
                                      case "End" -> Optional.of(data.samples().getFirst());
                                      default -> null;
                                    };
                                if (target != null) {
                                  event.preventDefault();
                                  target.ifPresent(next ->
                                      root.services()
                                          .focus(Objects.requireNonNull(refs.get(next.time()))));
                                }
                              }));
                })));
  }
}
