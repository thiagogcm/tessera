package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.TimeNavigation;
import java.util.function.LongFunction;

/// Accessible native controls for the same range as [TimeBrush]. The browser edits offsets relative
/// to the first allowed instant, keeping large epoch timestamps out of doubles.
public enum TimeSlider {
  START,
  END;

  /// Wrap a labelled `input(InputType.RANGE)`. Each increment moves one grid position. Labels and
  /// callbacks still use the original time units.
  public LiveElement bind(
      TagElement input, TimeNavigation navigation, LongFunction<String> format) {
    var view = navigation.viewport();
    var window = view.window();
    long step = view.step();
    long min = this == START ? view.domain().start() : window.start() + step;
    long max = this == START ? window.end() - step : view.domain().end();
    long steps = (max - min) / step;
    long current = this == START ? window.start() : window.end();
    var range =
        input
            .toTagElement()
            .attr("dir", "ltr")
            .attr("min", "0")
            .attr("max", Long.toString(steps))
            .attr("step", "1")
            .ariaValueText(format.apply(current));
    return LiveElement.of(range)
        .bindValue(Long.toString((current - min) / step))
        .onValueChange(text -> {
          // The browser value uses the rendered origin. The other handle may already have moved.
          var latest = navigation.viewport();
          if (!latest.domain().equals(view.domain()) || latest.step() != step) {
            return;
          }
          long requested = min + step * Math.clamp(Math.round(Double.parseDouble(text)), 0, steps);
          var active = latest.window();
          var next =
              this == START
                  ? latest.brush(Math.min(requested, active.end() - step), active.end())
                  : latest.brush(active.start(), Math.max(requested, active.start() + step));
          if (!next.equals(latest)) {
            navigation.navigate(next);
          }
        });
  }
}
