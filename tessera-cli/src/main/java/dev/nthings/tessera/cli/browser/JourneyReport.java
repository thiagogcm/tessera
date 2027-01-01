package dev.nthings.tessera.cli.browser;

import dev.nthings.tessera.cli.browser.JourneyPlan.Preferences;
import dev.nthings.tessera.cli.browser.JourneyPlan.Viewport;
import dev.nthings.tessera.cli.publication.Publications;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// What a journey asks for and, after a run, what the browser showed. Plan values, page text and
/// URLs stay out of it. `width` and `height` are the viewport at the start.
record JourneyReport(
    Publications.Snapshot snapshot,
    String engine,
    String engineVersion,
    int width,
    int height,
    double density,
    Preferences preferences,
    int timeoutMs,
    List<String> actions,
    List<Observation> steps,
    List<String> resources,
    List<Transfer> network) {

  /// The page after one step.
  record Observation(
      int step,
      String action,
      Viewport viewport,
      Preferences preferences,
      Object focus,
      Object measurement) {}

  /// One request to the site.
  record Transfer(
      int startedStep,
      @Nullable Integer completedStep,
      String type,
      List<String> resources,
      @Nullable Integer publishedBytes,
      @Nullable Integer encodedBodyBytes,
      int status,
      boolean simulated,
      boolean failed) {}

  /// The plan before any step runs.
  String describePlan() {
    return snapshot.describe()
        + "\nValidated "
        + actions
        + " resources "
        + resources
        + ". Review the plan and pass --run to execute.";
  }

  /// Every step and request of a run.
  String describeRun() {
    var text = new StringBuilder(snapshot.describe());
    text.append("\n")
        .append(engine)
        .append(" ")
        .append(engineVersion)
        .append(" ")
        .append(width)
        .append("x")
        .append(height)
        .append(" @")
        .append(density);
    for (var step : steps) {
      text.append("\n")
          .append(step.step())
          .append(" ")
          .append(step.action())
          .append(" at ")
          .append(step.viewport().width())
          .append("x")
          .append(step.viewport().height())
          .append(" focus ")
          .append(step.focus())
          .append(" ")
          .append(step.measurement());
    }
    for (var transfer : network) {
      text.append("\n").append(transfer);
    }
    return text.toString();
  }
}
