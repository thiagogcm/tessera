package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.WorkerEvent;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import org.jspecify.annotations.Nullable;

/// Refine an estimate while preparing the next sample. Only starting a new calculation replaces the
/// effect, so an edit never disturbs an in-flight calculation.
final class WorkerDemo {
  private record Run(int number, boolean continuous, byte[] sample) {}

  private int revision;
  private String draft = "13 17 22 22 25 27 28 33 46 95 121 220";
  private @Nullable Run run;
  private String status = "Ready";
  private String summary = "";
  private String interval = "";

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new WorkerDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var current = run;
    return LiveElement.of(Elements.section().ariaLabel("Latency sample"))
        .children(
            LiveContent.of(
                Elements.p(
                    "Estimate a 95% bootstrap interval for the mean. Use space-separated times from 0 to 255 ms.")),
            LiveElement.of(Elements.label().text("Response times (ms)"))
                .child(
                    LiveElement.of(Forms.input("sample", InputType.TEXT))
                        .bindValue(draft)
                        .onValueChange(value -> draft = value)),
            Ui.button("Estimate", root.update(() -> begin(false))),
            Ui.button("Keep refining", root.update(() -> begin(true))),
            Ui.button(
                "Cancel",
                root.update(() -> {
                  run = null;
                  status = "Cancelled";
                })),
            LiveContent.of(Elements.p(status).role(Role.STATUS)),
            LiveContent.of(Elements.p(summary)),
            LiveContent.of(Elements.p(interval)),
            current == null
                ? Live.fragment()
                : Live.effect("sample-" + current.number(), owner -> start(owner, current)),
            Ui.button("Close sampler", root::close));
  }

  private void begin(boolean continuous) {
    run = null;
    summary = "";
    interval = "";
    var values = draft.strip().split("\\s+");
    if (values.length < 2 || values.length > 1024) {
      status = "Enter between 2 and 1024 measurements.";
      return;
    }
    var sample = new byte[values.length];
    for (var i = 0; i < values.length; i++) {
      int value;
      try {
        value = Integer.parseInt(values[i]);
      } catch (NumberFormatException ignored) {
        value = -1;
      }
      if (value < 0 || value > 255) {
        status = "Use whole milliseconds from 0 to 255.";
        return;
      }
      sample[i] = (byte) value;
    }
    run = new Run(++revision, continuous, sample);
    status = "Starting";
  }

  private void start(BrowserServices owner, Run current) {
    var worker =
        owner.worker(
            "latency",
            event -> {
              switch (event) {
                case WorkerEvent.Text(String progress) -> summary = progress;
                case WorkerEvent.Bytes(byte[] bounds) -> {
                  interval = "95% interval " + (bounds[0] & 255) + "–" + (bounds[1] & 255) + " ms";
                  status = current.continuous() ? "Refining" : "Estimate ready";
                  if (!current.continuous()) {
                    run = null;
                  }
                }
                case WorkerEvent.Failure(var stage, String message) -> {
                  run = null;
                  status = stage + " – " + message;
                }
              }
            });
    worker.send(current.continuous() ? "continuous" : "once");
    worker.send(current.sample());
  }
}
