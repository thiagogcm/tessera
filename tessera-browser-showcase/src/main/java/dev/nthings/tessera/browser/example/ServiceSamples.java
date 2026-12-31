package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.browser.visualization.TimeCursor;
import dev.nthings.tessera.core.AriaPopup;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.visualization.SeriesView;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// One tab stop in a native table, in the same second as the charts. The header buttons follow the
/// order on screen (newest first), including across gaps in the feed.
final class ServiceSamples {
  private final ElementRef disclosure = ElementRef.scoped("samples");
  private boolean expanded;
  private @Nullable ServiceChart rendered;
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
                              expanded = root.services().element(disclosure).isOpen();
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
    if (rows == null || rendered != chart) {
      rendered = chart;
      rows = table(root, chart, cursor, inspector);
    }
    return details.child(rows);
  }

  private LiveContent table(
      BrowserRoot root, ServiceChart chart, TimeCursor cursor, ServiceInspector inspector) {
    var buttons = cursor.rows(root);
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
                  var pair = sample.value();
                  var report = pair.current().or(pair::reference).orElseThrow();
                  var button =
                      ServiceDemo.linkButton(text(clock(time)))
                          .ariaHasPopup(AriaPopup.DIALOG)
                          .ariaLabel(
                              (pair.current().isPresent()
                                      ? "Inspect "
                                      : "Inspect previous period for ")
                                  + chart.reading(sample));
                  return at.place(
                      buttons.button(time, button, () -> inspector.open(report, null, null)));
                })));
  }
}
