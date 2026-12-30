package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveField;
import dev.nthings.tessera.browser.WorkerEvent;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Tokens;
import org.jspecify.annotations.Nullable;

/// Refine an estimate while preparing the next sample. Only starting a new calculation replaces the
/// effect, so an edit never disturbs an in-flight calculation.
final class WorkerDemo {
  private record Run(int number, boolean continuous, byte[] sample) {}

  private int revision;
  private LatencyInput draft = LatencyInput.read("13 17 22 22 25 27 28 33 46 95 121 220");
  private String submitted = "";
  private @Nullable Run run;
  private String status = "Ready";
  private String summary = "";
  private String interval = "";

  static BrowserRoot mount(String host) {
    var sampler = new WorkerDemo();
    return BrowserRoot.mount(host, context -> sampler.view(context.root(), host));
  }

  private LiveContent view(BrowserRoot root, String host) {
    var current = run;
    var invalid = draft.error() != null;
    var field =
        LiveField.of(
            Field.of(
                    "Response times (ms)",
                    Forms.input("sample", InputType.TEXT).inlineSize(pct(100)))
                .validation(invalid, draft.error()),
            control ->
                control
                    .bindValue(draft.text())
                    .onValueChange(value -> draft = LatencyInput.read(value)));
    var actions =
        LiveElement.of(div().flex().flexWrap().gap(px(8)))
            .children(
                Ui.button(
                    Button.of("Estimate").onlyIf(invalid, Button::disabled),
                    root.update(() -> begin(false))),
                Ui.button(
                    Button.of("Keep refining")
                        .variant(Variant.OUTLINE)
                        .onlyIf(invalid, Button::disabled),
                    root.update(() -> begin(true))),
                Ui.button(
                    Button.of("Cancel")
                        .variant(Variant.GHOST)
                        .onlyIf(current == null, Button::disabled),
                    root.update(() -> {
                      run = null;
                      status = "Cancelled";
                    })));
    var input =
        LiveElement.of(
                div()
                    .grid()
                    .gap(px(16))
                    .p(px(20))
                    .rounded(Tokens.RADIUS_XL)
                    .bg(Tokens.SURFACE_CARD)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE)))
            .child(field)
            .ifPresent(draft.preview(), LiveElement::child)
            .child(actions);
    var footer =
        LiveElement.of(div().flex().flexWrap().justifyBetween().itemsCenter().gap(px(8)))
            .child(Elements.small("Calculations stay in this tab.").textColor(Tokens.TEXT_MUTED))
            .child(
                Ui.button(
                    Button.of("Reset sampler").variant(Variant.GHOST),
                    () -> {
                      root.close();
                      mount(host);
                    }));
    return LiveElement.of(Elements.section().ariaLabel("Latency sample").grid().gap(px(16)))
        .child(input)
        .child(result())
        .child(
            current == null
                ? Live.fragment()
                : Live.effect("sample-" + current.number(), owner -> start(owner, current)))
        .child(footer);
  }

  private TagElement result() {
    var previous = !submitted.isEmpty() && !submitted.equals(draft.text());
    var header =
        div(
                Elements.strong(previous ? "Estimate for previous input" : "Mean latency"),
                Elements.span(status).role(Role.STATUS).textColor(Tokens.ACCENT_TEXT))
            .flex()
            .flexWrap()
            .justifyBetween()
            .gap(px(8));
    var result =
        div(header)
            .grid()
            .gap(px(6))
            .p(px(20))
            .rounded(Tokens.RADIUS_XL)
            .bg(Tokens.SURFACE_SUBTLE)
            .tabularNums();
    if (submitted.isEmpty()) {
      return result.child(
          p("Estimate once or keep refining while you edit the next sample.")
              .textColor(Tokens.TEXT_MUTED));
    }
    return result.child(p(summary)).child(p(interval).fontWeight(600));
  }

  private void begin(boolean continuous) {
    submitted = draft.text();
    summary = "";
    interval = "";
    run = new Run(++revision, continuous, draft.sample());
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
