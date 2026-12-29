package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.*;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.TimePlot;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/// The simulator records one burst and an independent deployment per minute. These describe the
/// whole service even when an operator filters the displayed requests.
final class ServiceTimeline {
  private record Note(String label, String source) {}

  private final List<Interval<Note>> events = new ArrayList<>();

  ServiceTimeline(TimeWindow window) {
    for (long start = window.start() / 60 * 60; start <= window.end(); start += 60) {
      var spike = ServiceFeed.spike(start);
      var rollout = start + 36;
      events.add(
          new Interval<>(
              "burst-" + start,
              spike.start(),
              spike.end(),
              new Note("Latency spike", "Load simulator")));
      events.add(
          new Interval<>(
              "rollout-" + start,
              rollout,
              rollout,
              new Note("Checkout rollout", "Deployment log")));
    }
    // A span touching an edge has no painted area, but the endpoint is a reported second.
    events.removeIf(event -> event.end() < window.start() || event.start() > window.end());
  }

  static Optional<TimeWindow> comparableSpike(TimeWindow domain) {
    var spike = ServiceFeed.spike(domain.end() / 60 * 60);
    if (spike.end() > domain.end()) {
      spike = ServiceFeed.spike(domain.end() / 60 * 60 - 60);
    }
    return spike.start() - spike.duration() > domain.start()
        ? Optional.of(spike)
        : Optional.empty();
  }

  private static String describe(Interval<Note> event) {
    String time = clock(event.start());
    if (event.duration() > 0) {
      time += "–" + clock(event.end());
    }
    return time + " · " + event.value().label() + " · " + event.value().source();
  }

  TagElement marks(TimePlot plot) {
    var layer = el(SvgTag.G).pointerEventsNone();
    for (var event : events) {
      plot.annotation(event)
          .or(() -> Optional.of(plot.rule(Math.max(event.start(), plot.window().start()))))
          .ifPresent(mark -> {
            if (event.duration() == 0) {
              mark.stroke(GOLD).strokeWidth(px(2)).strokeDashes(9, 3);
            } else {
              mark.fill(RED)
                  .attr("fill-opacity", ".11")
                  .stroke(RED)
                  .attr("stroke-opacity", ".7")
                  .nonScalingStroke();
            }
            layer.child(
                mark.on(Media.FORCED_COLORS, s -> s.stroke(CssColor.currentColor()))
                    .child(el(SvgTag.TITLE).text(describe(event)))
                    .key(event.key()));
          });
    }
    return layer;
  }

  String at(long time) {
    return events.stream()
        .filter(event -> event.start() <= time && time <= event.end())
        .map(ServiceTimeline::describe)
        .collect(Collectors.joining(" / "));
  }

  TagElement key() {
    var key = row().role(Role.GROUP).ariaLabel("Timeline annotations").fontSize(px(13));
    if (events.isEmpty()) {
      return key.boolAttr("hidden");
    }
    for (var event : events) {
      boolean point = event.duration() == 0;
      key.child(
          span((point ? "Line · " : "Shading · ") + describe(event)).textColor(point ? GOLD : RED));
    }
    if (events.size() > 1) {
      key.child(span("Timing alone cannot establish a cause.").textColor(DIM));
    }
    return key;
  }
}
