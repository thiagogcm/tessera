package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.visualization.BandScale;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

/// A fixed build in dependency order, with parallel workers and no queuing delay. Timing and slack
/// are in seconds. Each node has a preferred vertical lane.
final class BuildRun {
  record Task(String title, int y, List<String> needs, ElementRef detail) {}

  final IntervalSeries<Task> tasks =
      new IntervalSeries<>(
          List.of(
              task("fetch", "Checkout", 0, 6, 128),
              task("compile", "Compile", 6, 22, 90, "fetch"),
              task("lint", "Lint", 6, 18, 216, "fetch"),
              task("tests", "Unit tests", 22, 47, 44, "compile"),
              task("image", "Web Image", 22, 56, 132, "compile"),
              task("bundle", "Bundle", 56, 65, 102, "tests", "image", "lint"),
              task("publish", "Publish", 65, 72, 102, "bundle")));
  final TimeWindow full = new TimeWindow(0, tasks.rows().getLast().end());
  private final Map<String, Integer> stages = new HashMap<>();
  private final Map<String, Long> slack = new HashMap<>();
  private final BandScale<Integer> columns;

  BuildRun() {
    int count = 0;
    for (var row : tasks.rows()) {
      int stage = 0;
      for (var dependency : row.value().needs()) {
        stage = Math.max(stage, Objects.requireNonNull(stages.get(dependency)) + 1);
      }
      stages.put(row.key(), stage);
      count = Math.max(count, stage + 1);
    }
    columns = new BandScale<>(IntStream.range(0, count).boxed().toList());
    // A task may finish as late as its earliest consumer's latest start.
    var deadlines = new HashMap<String, Long>();
    for (var row : tasks.rows().reversed()) {
      long end = deadlines.getOrDefault(row.key(), full.end());
      slack.put(row.key(), end - row.end());
      for (var dependency : row.value().needs()) {
        deadlines.merge(dependency, end - row.duration(), Math::min);
      }
    }
  }

  private static Interval<Task> task(
      String key, String title, long start, long end, int y, String... needs) {
    return new Interval<>(
        key, start, end, new Task(title, y, List.of(needs), ElementRef.scoped("task-" + key)));
  }

  Interval<Task> row(String key) {
    return tasks.find(key).orElseThrow();
  }

  long slack(String key) {
    return Objects.requireNonNull(slack.get(key));
  }

  double column(String key) {
    return columns.center(Objects.requireNonNull(stages.get(key)));
  }
}
