package dev.nthings.tessera.cli;

import java.util.ArrayList;
import java.util.List;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;

@CommandDefinition(
    name = "inspect",
    description = "Inspect accessibility, layout or computed CSS in a local browser")
@Reference.Effects({"listen-loopback", "launch-browser", "execute-page-scripts"})
public final class Inspect extends ProjectCommands {
  @Argument(required = true, description = "Site route")
  private String route = "";

  @Option(name = "selector", description = "CSS target. Defaults to the body for --accessibility")
  private String selector = "";

  @Option(
      name = "layout",
      hasValue = false,
      description =
          "Measure boxes, overflow and edge alignment in CSS pixels instead of a property")
  private boolean layout;

  @Option(
      name = "accessibility",
      hasValue = false,
      exclusiveWith = "layout",
      description = "Read the accessible roles, names, states and text of a page or subtree")
  private boolean accessibility;

  @Option(
      name = "property",
      exclusiveWith = {"layout", "accessibility"},
      description = "CSS property or token")
  private String property = "";

  @OptionList(
      name = "width",
      defaultValue = "1440",
      valueSeparator = OptionList.NO_SEPARATOR,
      description = "Viewport width in pixels, repeat for comparison. Defaults to 1440")
  private List<Integer> widths = new ArrayList<>();

  @Option(name = "engine", defaultValue = "chromium", description = "chromium (default) or firefox")
  private String engine = "chromium";

  @Option(
      name = "ready",
      description = "Wait for this CSS selector to be visible before measuring a live page")
  private String ready = "";

  @Option(name = "state", defaultValue = "rest", description = "rest (default), hover or focus")
  private String state = "rest";

  @Override
  Reply execute(ProjectRun site) throws InterruptedException {
    if (!accessibility && (selector.isBlank() || (!layout && property.isBlank()))) {
      return Reply.usage("Use --accessibility, or specify --selector with --layout or --property.");
    }
    var mode =
        accessibility ? Inspection.ACCESSIBILITY : layout ? Inspection.LAYOUT : Inspection.PROPERTY;
    String target = selector.isBlank() ? "body" : selector;
    if (!Browsers.ENGINES.contains(engine) || !List.of("rest", "hover", "focus").contains(state)) {
      return Reply.usage("Choose chromium or firefox and one of rest, hover or focus.");
    }
    if (widths.stream().anyMatch(w -> w <= 0)) {
      return Reply.usage("Specify a positive number of pixels for each --width.");
    }
    return site.invoke(
        new Measure(route, target, mode, property, List.copyOf(widths), engine, state, ready));
  }
}
