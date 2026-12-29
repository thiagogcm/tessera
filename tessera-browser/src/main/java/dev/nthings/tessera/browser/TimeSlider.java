package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.TimeViewport;
import java.util.function.Consumer;
import java.util.function.LongFunction;

/// Accessible native controls for the same range as [TimeBrush]. The browser edits offsets relative
/// to the first allowed instant, keeping large epoch timestamps out of doubles.
public enum TimeSlider {
  START,
  END;

  /// Wrap a labelled `input(InputType.RANGE)`. Changes preserve at least one unit between
  /// endpoints. Short domains step by one, longer ones use the browser's fractional stepping.
  public LiveElement bind(
      TagElement input,
      TimeViewport view,
      LongFunction<String> format,
      Consumer<TimeViewport> changed) {
    var window = view.window();
    long min = this == START ? view.domain().start() : window.start() + 1;
    long max = this == START ? window.end() - 1 : view.domain().end();
    long current = this == START ? window.start() : window.end();
    var range =
        input
            .copy()
            .attr("min", "0")
            .attr("max", Long.toString(max - min))
            .attr("step", max - min > 1000 ? "any" : "1")
            .ariaValueText(format.apply(current));
    return LiveElement.of(range)
        .bindValue(Long.toString(current - min))
        .onValueChange(text -> {
          long next = min + Math.clamp(Math.round(Double.parseDouble(text)), 0, max - min);
          changed.accept(
              this == START ? view.brush(next, window.end()) : view.brush(window.start(), next));
        });
  }
}
