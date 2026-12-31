package dev.nthings.tessera.cli.browser;

import dev.nthings.tessera.cli.browser.JourneyReport.Observation;
import dev.nthings.tessera.cli.browser.JourneyReport.Transfer;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.document.PageAddress;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// A journey whose plan, route, snapshot and resource names were checked. It names no browser type,
/// so a plan can be reviewed on a machine without the browser tools. `resources` maps the names a
/// plan can use to the paths they request.
public record PreparedJourney(
    Project project,
    Request.Journey request,
    JourneyPlan plan,
    PageAddress start,
    Publications.Publication content,
    Map<String, String> resources) {

  /// Checks a journey, then runs it when the request says so.
  public static Reply run(Project project, Request.Journey request) {
    PreparedJourney journey;
    try {
      journey = check(project, request);
    } catch (Refusal refusal) {
      return refusal.reply();
    }
    if (request.run()) {
      return new BrowserJourney(journey).execute();
    }
    var report = journey.report("", List.of(), List.of());
    return Reply.ok(report, report.describePlan());
  }

  private static PreparedJourney check(Project project, Request.Journey request) {
    var plan = plan(request);
    if (plan.touches() && !request.engine().equals("chromium")) {
      throw new Refusal(
          Reply.usage("A touch needs --engine chromium. Press a mouse in other browsers."));
    }
    var start = start(request);
    Publications.Publication content;
    try {
      content = Publications.load(project, request.id(), "");
    } catch (IOException | RuntimeException missing) {
      throw new Refusal(Publications.unavailable(project, request.id()));
    }
    if (!content.site().pages().containsKey(start.routePath())) {
      throw new Refusal(
          Reply.fail(
              3,
              "route.notFound",
              "Choose a route in the prepared publication.",
              List.of(Reply.command("api", "journey"))));
    }
    var resources = resources(content, start);
    requireKnown(plan, resources);
    return new PreparedJourney(project, request, plan, start, content, resources);
  }

  private static JourneyPlan plan(Request.Journey request) {
    try {
      return JourneyPlan.read(Path.of(request.plan()));
    } catch (IOException unreadable) {
      throw new Refusal(Reply.usage("Cannot read the journey file. Check --plan."));
    } catch (IllegalArgumentException invalid) {
      throw new Refusal(Reply.usage(invalid.getMessage()));
    }
  }

  private static PageAddress start(Request.Journey request) {
    var route = request.route();
    if (route.contains("?") || route.contains("#") || route.startsWith("//")) {
      throw new Refusal(Reply.usage("Choose a local route without a query or fragment."));
    }
    try {
      return PageAddress.of(route);
    } catch (IllegalArgumentException invalid) {
      throw new Refusal(Reply.usage("Choose a valid local route."));
    }
  }

  private static Map<String, String> resources(
      Publications.Publication content, PageAddress start) {
    var page = content.site().page(start.routePath());
    var paths = new LinkedHashMap<String, String>();
    page.bundles().forEach(bundle -> bundle.resources().forEach(paths::putIfAbsent));
    page.workers().forEach(worker -> paths.putAll(worker.resources()));
    var files = content.site().assets();
    paths.replaceAll((_, path) -> Objects.requireNonNull(files.get(path)).url());
    return paths;
  }

  private static void requireKnown(JourneyPlan plan, Map<String, String> resources) {
    int index = 0;
    for (var step : plan.steps()) {
      index++;
      var resource = step.get("resource");
      if (!resource.isEmpty() && !resources.containsKey(resource)) {
        throw new Refusal(
            Reply.usage(
                "Unknown resource for this route at step "
                    + index
                    + ". Available resources "
                    + resources.keySet()));
      }
    }
  }

  JourneyReport report(String engineVersion, List<Observation> steps, List<Transfer> network) {
    return new JourneyReport(
        content.snapshot(),
        request.engine(),
        engineVersion,
        plan.viewport().width(),
        plan.viewport().height(),
        plan.density(),
        plan.preferences(),
        plan.timeoutMs(),
        plan.steps().stream().map(step -> step.action().id()).toList(),
        steps,
        List.copyOf(resources.keySet()),
        network);
  }
}
