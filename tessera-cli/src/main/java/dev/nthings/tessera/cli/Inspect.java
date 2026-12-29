package dev.nthings.tessera.cli;

import java.util.ArrayList;
import java.util.List;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;

@CommandDefinition(
    name = "inspect",
    description = "Inspect layout or trace computed CSS back to Java in a local browser")
@Reference.Effects({"listen-loopback", "launch-browser", "execute-page-scripts"})
public final class Inspect extends ProjectCommands {
  @Argument(required = true, description = "Site route")
  private String route = "";

  @Option(
      name = "selector",
      required = true,
      description = "CSS selector. Match one element for CSS or interaction")
  private String selector = "";

  @Option(
      name = "layout",
      hasValue = false,
      description =
          "Measure boxes, overflow and edge alignment in CSS pixels instead of a property")
  private boolean layout;

  @Option(name = "property", exclusiveWith = "layout", description = "CSS property or token")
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
    if (selector.isBlank() || (!layout && property.isBlank())) {
      return Reply.usage("Specify --selector and either --layout or a nonempty --property.");
    }
    if (!Browsers.ENGINES.contains(engine) || !List.of("rest", "hover", "focus").contains(state)) {
      return Reply.usage("Choose chromium or firefox and one of rest, hover or focus.");
    }
    if (widths.stream().anyMatch(w -> w <= 0)) {
      return Reply.usage("Specify a positive number of pixels for each --width.");
    }
    return site.invoke(
        new Measure(route, selector, property, List.copyOf(widths), engine, state, ready));
  }
}
