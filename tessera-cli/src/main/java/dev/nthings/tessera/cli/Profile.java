package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.Browsers.Engine;
import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Argument;
import org.aesh.command.option.Option;

@CommandDefinition(
    name = "profile",
    description = "Measure animation cadence, canvas writes and worker traffic in a local browser")
@Reference.Effects({
  "skip-project-with-snapshot",
  "listen-loopback",
  "launch-browser",
  "execute-page-scripts"
})
public final class Profile extends ProjectCommands {
  @Argument(required = true, description = "Site route")
  private String route = "";

  @Option(
      name = "snapshot",
      exclusiveWith = {"resolve", "reuse"},
      description = "Publication ID from build or prepare. Skip compilation and project code.")
  private String snapshot = "";

  @Option(name = "engine", defaultValue = "chromium", description = "Browser to use")
  private Engine engine = Engine.CHROMIUM;

  @Option(
      name = "uncapped",
      hasValue = false,
      description = "Ask Chromium to disable the frame cap and GPU vsync for a throughput run")
  private boolean uncapped;

  @Option(name = "width", defaultValue = "1280", description = "Viewport width in CSS pixels")
  private int width = 1280;

  @Option(name = "height", defaultValue = "800", description = "Viewport height in CSS pixels")
  private int height = 800;

  @Option(
      name = "ready",
      description = "Wait for this CSS selector to become visible before warmup")
  private String ready = "";

  @Option(
      name = "warmup",
      defaultValue = "1s",
      description = "Time to settle before sampling, 0ms to 30s")
  private String warmup = "1s";

  @Option(name = "duration", defaultValue = "5s", description = "Sampling time, 100ms to 120s")
  private String duration = "5s";

  @Override
  Reply execute(ProjectRun site) throws InterruptedException {
    if (uncapped && engine != Engine.CHROMIUM) {
      return Reply.usage("--uncapped requires --engine chromium.");
    }
    if (width < 1 || height < 1 || width > 8192 || height > 8192 || width * height > 64000000) {
      return Reply.usage(
          "Choose a viewport from 1 to 8192 pixels on each side and at most 64 million pixels.");
    }
    int wait = millis(warmup);
    int sample = millis(duration);
    if (wait < 0 || wait > 30000 || sample < 100 || sample > 120000) {
      return Reply.usage(
          "Specify --warmup from 0ms to 30s and --duration from 100ms to 120s with a whole number and a unit, for example 1500ms or 5s.");
    }
    var profile =
        new Request.Profile(route, engine.id(), width, height, ready, wait, sample, uncapped);
    return site.invoke(snapshot.isEmpty() ? profile : new Request.ReplayProfile(snapshot, profile));
  }

  private static int millis(String time) {
    if (!time.matches("[0-9]{1,6}m?s")) {
      return -1;
    }
    boolean ms = time.endsWith("ms");
    return Integer.parseInt(time.substring(0, time.length() - (ms ? 2 : 1))) * (ms ? 1 : 1000);
  }
}
