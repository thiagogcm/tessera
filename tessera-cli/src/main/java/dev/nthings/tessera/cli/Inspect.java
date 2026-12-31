package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.Browsers.Engine;
import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.cli.protocol.Request.Replay;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;
import org.aesh.command.option.OptionList;

@CommandDefinition(
    name = "inspect",
    description =
        "Inspect keyboard focus, accessibility, layout or computed CSS in a local browser")
@Reference.Effects({
  "skip-project-with-snapshot",
  "listen-loopback",
  "launch-browser",
  "execute-page-scripts",
  "send-keys-with-press"
})
public final class Inspect extends ProjectCommands {
  @Option(
      name = "snapshot",
      exclusiveWith = {"resolve", "reuse"},
      description = "Publication ID from prepare. Skip compilation and project code.")
  private String snapshot = "";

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

  @Option(name = "from", description = "Focus one CSS match before the first --press")
  private String from = "";

  @OptionList(
      name = "press",
      valueSeparator = OptionList.NO_SEPARATOR,
      description =
          "Send a key and report focus. Repeat in order, for example Tab, Shift+Tab, Enter or Escape")
  private List<String> keys = new ArrayList<>();

  @OptionList(
      name = "width",
      defaultValue = "1440",
      valueSeparator = OptionList.NO_SEPARATOR,
      description = "Viewport width in pixels, repeat for comparison. Defaults to 1440")
  private List<Integer> widths = new ArrayList<>();

  @Option(
      name = "engine",
      defaultValue = "chromium",
      description = "Browser to use, defaults to chromium")
  private Engine engine = Engine.CHROMIUM;

  @Option(
      name = "ready",
      description = "Wait for this CSS selector to be visible before measuring a live page")
  private String ready = "";

  private enum State {
    REST,
    HOVER,
    FOCUS
  }

  @Option(
      name = "state",
      defaultValue = "rest",
      description = "Input state of the target, defaults to rest")
  private State state = State.REST;

  @Override
  Reply execute(ProjectRun site) throws InterruptedException {
    if (!from.isBlank() && keys.isEmpty()) {
      return Reply.usage("Use --from with at least one --press.");
    }
    if (keys.stream().anyMatch(String::isBlank)) {
      return Reply.usage("Specify one key per --press. Use Space for the space bar.");
    }
    Inspection mode;
    if (accessibility) {
      mode = Inspection.ACCESSIBILITY;
    } else if (layout || !property.isBlank()) {
      mode = layout ? Inspection.LAYOUT : Inspection.PROPERTY;
      if (selector.isBlank()) {
        return Reply.usage("Use --selector for layout or computed CSS.");
      }
    } else if (!keys.isEmpty()) {
      mode = Inspection.KEYBOARD;
      if (!selector.isBlank() || state != State.REST) {
        return Reply.usage(
            "Use --from to set initial focus. For a final --selector or --state add --accessibility, --layout or --property.");
      }
    } else {
      return Reply.usage("Choose --press, --accessibility, --layout or --property.");
    }
    String target = accessibility && selector.isBlank() ? "body" : selector;
    if (widths.stream().anyMatch(w -> w <= 0)) {
      return Reply.usage("Specify a positive number of pixels for each --width.");
    }
    var measure =
        new Measure(
            route,
            target,
            mode,
            property,
            List.copyOf(widths),
            engine.id(),
            state.name().toLowerCase(Locale.ROOT),
            ready,
            from,
            List.copyOf(keys));
    return site.invoke(snapshot.isEmpty() ? measure : new Replay(snapshot, measure));
  }
}
