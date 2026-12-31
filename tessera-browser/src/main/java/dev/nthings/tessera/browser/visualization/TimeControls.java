package dev.nthings.tessera.browser.visualization;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.TimeNavigation;
import dev.nthings.tessera.visualization.TimeViewport;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/// Native controls for the same range as a [TimeBrush] or [SeriesOverview]. Construct while
/// rendering. Each input reads the latest selection, including edits made before the next render.
///
/// ```java
/// var range = new TimeControls(root, view, this::clock);
/// panel.child(range.preset(button("15 seconds"), 15))
///     .child(range.panBuckets(button("Earlier"), -5))
///     .child(range.endpoints("Start", "End"));
/// ```
public final class TimeControls {
  private final BrowserRoot root;
  private final TimeNavigation navigation;
  private final LongFunction<String> format;

  public TimeControls(BrowserRoot root, TimeNavigation navigation, LongFunction<String> format) {
    this.root = root;
    this.navigation = navigation;
    this.format = format;
  }

  /// Two wrapping, labelled sliders. The visible readings and accessible values use the same
  /// formatter. Set the font, text and accent colors on the parent. For custom layouts, bind
  /// individual inputs with [#start] and [#end].
  public LiveElement endpoints(String start, String end) {
    var window = navigation.viewport().window();
    return LiveElement.of(div().flex().flexWrap().gap(rem(.75)).minInlineSize(zero()))
        .child(endpoint(start, window.start(), this::start))
        .child(endpoint(end, window.end(), this::end));
  }

  private LiveElement endpoint(String name, long time, Function<TagElement, LiveElement> bind) {
    var field = input(InputType.RANGE).ariaLabel(name).flexGrow(1).minInlineSize(zero());
    return LiveElement.of(
            label(span(name), span(format.apply(time)).ariaHidden(true).tabularNums())
                .flex()
                .itemsCenter()
                .flexGrow(1)
                .gap(rem(.5))
                .minInlineSize(zero()))
        .child(bind.apply(field));
  }

  /// Bind a labelled `input(InputType.RANGE)` to the first visible time. Each increment moves one
  /// grid position and at least one interval stays visible.
  public LiveElement start(TagElement input) {
    var view = navigation.viewport();
    var window = view.window();
    return slider(
        input,
        view,
        window.start(),
        view.domain().start(),
        window.end() - view.step(),
        TimeViewport::withStart);
  }

  /// Bind a labelled `input(InputType.RANGE)` to the last visible time.
  public LiveElement end(TagElement input) {
    var view = navigation.viewport();
    var window = view.window();
    return slider(
        input,
        view,
        window.end(),
        window.start() + view.step(),
        view.domain().end(),
        TimeViewport::withEnd);
  }

  @FunctionalInterface
  private interface Edit {
    TimeViewport apply(TimeViewport current, long time);
  }

  // The browser edits grid positions relative to the first allowed time, keeping large epoch
  // timestamps out of doubles.
  private LiveElement slider(
      TagElement input, TimeViewport view, long time, long min, long max, Edit edit) {
    long step = view.step();
    long steps = (max - min) / step;
    var range =
        input
            .toTagElement()
            .attr("dir", "ltr")
            .attr("min", "0")
            .attr("max", Long.toString(steps))
            .attr("step", "1")
            .ariaValueText(format.apply(time));
    return LiveElement.of(range)
        .bindValue(Long.toString((time - min) / step))
        .onValueChange(text -> {
          // The other handle may have moved since this position was rendered.
          var latest = navigation.viewport();
          if (latest.sameGrid(view)) {
            long position = Math.clamp(Math.round(Double.parseDouble(text)), 0, steps);
            navigation.navigate(edit.apply(latest, min + step * position));
          }
        });
  }

  /// Button for a span in reporting buckets, centered on the current range.
  public LiveElement preset(TagElement button, long buckets) {
    return preset(button, buckets, current -> current.window().timeAt(.5));
  }

  /// Choose the center at activation time, for example from a pinned sample. The pressed state
  /// reflects the current length. Presets larger than the domain are disabled.
  public LiveElement preset(TagElement button, long buckets, ToLongFunction<TimeViewport> center) {
    if (buckets < 2) {
      throw new IllegalArgumentException("Choose at least two buckets for a time range");
    }
    var view = navigation.viewport();
    boolean selected = view.window().duration() / view.step() == buckets - 1;
    var host = button.toTagElement().attr("type", "button").ariaPressed(selected);
    if (view.domain().duration() / view.step() < buckets - 1) {
      host.boolAttr("disabled");
    }
    return LiveElement.of(host)
        .onClick(
            root.update(() -> {
              var current = navigation.viewport();
              navigation.navigate(current.centeredBuckets(center.applyAsLong(current), buckets));
            }));
  }

  /// Move by a signed number of reporting buckets. Disable the button at a boundary.
  public LiveElement panBuckets(TagElement button, long buckets) {
    var view = navigation.viewport();
    var host =
        button
            .toTagElement()
            .attr("type", "button")
            .ariaDisabled(view.panBuckets(buckets).equals(view));
    // A native disabled button drops keyboard focus at the edge. Keep the target in the tab
    // order and check the current range on every activation, including before the next paint.
    return LiveElement.of(host)
        .onClick(
            root.update(() -> {
              navigation.navigate(navigation.viewport().panBuckets(buckets));
            }));
  }
}
