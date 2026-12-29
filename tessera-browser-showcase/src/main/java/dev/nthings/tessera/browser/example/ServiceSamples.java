package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveComponent;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTree;
import dev.nthings.tessera.browser.TimeCursor;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.visualization.SeriesView;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;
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
    entryTime = cursor.position(chart.series()).map(Sample::time).orElse(0L);
    if (rows == null || rendered != chart) {
      rendered = chart;
      rows = table(root, chart, cursor, inspector);
    }
    return details.child(rows);
  }

  private LiveContent table(
      BrowserRoot root, ServiceChart chart, TimeCursor cursor, ServiceInspector inspector) {
    var data = chart.series();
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
                  var label = "Inspect " + ServiceChart.describe(sample) + chart.context(time);
                  return at.place(
                      entry(
                          time,
                          tabIndex -> {
                            var button =
                                ServiceDemo.linkButton(text(clock(time)))
                                    .id(ref)
                                    .tabIndex(tabIndex)
                                    .ariaLabel(label);
                            return inspector
                                .trigger(root, button, sample, null, null)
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
                                                .focus(
                                                    Objects.requireNonNull(refs.get(next.time()))));
                                      }
                                    });
                          }));
                })));
  }

  // Keep row content and focus references for the snapshot. A change of position only
  // replaces the two controls entering or leaving the tab order.
  private LiveComponent entry(long time, IntFunction<LiveElement> create) {
    return new LiveComponent() {
      private @Nullable LiveTree cached;
      private boolean tabStop;

      @Override
      public LiveContent expand(LiveContext context) {
        if (cached == null || tabStop != (time == entryTime)) {
          tabStop = time == entryTime;
          cached = create.apply(tabStop ? 0 : -1).intoLiveTree();
        }
        return cached;
      }
    };
  }
}
