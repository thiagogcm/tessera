package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.Effect;
import dev.nthings.tessera.browser.FetchResult;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.CssLength;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.HexFormat;
import java.util.zip.CRC32;

/// Browser services through element references: focus return, scrolling, text selection, the
/// clipboard, dialogs, popovers, media, timers and requests, each surviving updates and released
/// when the root closes.
final class ServicesDemo {
  private final ElementRef draft = ElementRef.scoped("draft");
  private final ElementRef dialog = ElementRef.scoped("dialog");
  private final ElementRef opener = ElementRef.scoped("opener");
  private final ElementRef menu = ElementRef.scoped("menu");
  private final ElementRef audio = ElementRef.scoped("audio");
  private final ElementRef confirm = ElementRef.scoped("confirm");
  private final ElementRef end = ElementRef.scoped("end");
  private final WidthDemo width = new WidthDemo();
  private boolean showDetails;
  private int generation;
  private String draftText = "Hello services";
  private String status = "idle";

  private final Effect.Resource<BrowserServices.Latest> feedback =
      Effect.resource(BrowserServices::latest);

  private ServicesDemo() {}

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ServicesDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var services = root.services();
    var owned =
        Modal.of("Confirm later")
            .scopeId("confirm")
            .bindDialog(confirm)
            .bodyText("Opened by a timer");
    return LiveElement.of(
            Elements.section()
                .ariaLabel("Browser services")
                .children(
                    Elements.h2().text("Browser services"),
                    Elements.p().role(Role.STATUS).text(status)))
        .child(
            LiveElement.of(Elements.input(InputType.TEXT).id(draft).ariaLabel("Draft"))
                .bindValue(draftText)
                .onValueChange(value -> {
                  feedback.get().cancel();
                  draftText = value;
                  status = "editing";
                }))
        .children(
            Ui.button("Select first word", () -> services.element(draft).select(0, 5)),
            Ui.button(
                "Read selection",
                root.update(() -> {
                  var selection = services.element(draft).selection();
                  status = "selection " + selection.start() + "-" + selection.end();
                })),
            Ui.button("Show the end", () -> services.element(end).scrollIntoView()),
            Ui.button(
                "Copy draft",
                () ->
                    feedback
                        .get()
                        .replace(copy ->
                            copy.copyText(
                                draftText,
                                () -> {
                                  status = "copied";
                                  copy.timeout(Duration.ofSeconds(4), () -> status = "idle");
                                },
                                reason -> status = "not copied: " + reason))),
            LiveElement.of(Elements.button().id(opener).text("Open services dialog"))
                .onClick(() -> services.element(dialog).showModal())
                .key("opener-" + generation),
            LiveElement.of(
                    Elements.dialog()
                        .id(dialog)
                        .ariaLabel("Services dialog")
                        .child(
                            showDetails
                                ? Elements.p("Settings apply to this session.")
                                : Elements.empty()))
                .children(
                    Ui.button(
                        showDetails ? "Hide details" : "Show details",
                        root.update(() -> showDetails = !showDetails)),
                    Ui.button("Close services dialog", () -> services.element(dialog).close()),
                    Ui.button(
                        "Save settings",
                        () -> {
                          generation++;
                          services.element(dialog).close();
                          // The new opener exists only after the next commit.
                          services.afterRender(() -> services.element(opener).focus());
                        })),
            Ui.button("Toggle menu", () -> services.element(menu).togglePopover()))
        .child(Elements.div().id(menu).popover(PopoverMode.MANUAL).text("Menu"))
        .child(Elements.audio().id(audio).attr("src", "/tone.wav").boolAttr("loop"))
        .children(
            Ui.button(
                "Play audio",
                () -> {
                  services.element(audio).muted(true);
                  services
                      .element(audio)
                      .play(() -> status = "playing", reason -> status = "rejected " + reason);
                }),
            Ui.button("Pause audio", root.update(() -> services.element(audio).pause())),
            Ui.button(
                "Read media",
                root.update(() -> {
                  var media = services.element(audio).media();
                  status =
                      "media paused=" + media.paused() + " advanced=" + (media.currentTime() > 0);
                })))
        .child(owned)
        .children(
            Ui.button(
                "Remind me in 5 seconds",
                root.update(() ->
                    services.timeout(
                        Duration.ofSeconds(5), () -> services.element(confirm).showModal()))),
            Ui.button(
                "Load greeting",
                () ->
                    feedback
                        .get()
                        .replace(load ->
                            load.fetchText(
                                "/greeting.txt", result -> status = formatFetch(result)))),
            Ui.button(
                "Load missing page",
                () ->
                    feedback
                        .get()
                        .replace(load ->
                            load.fetchText("/missing", result -> status = formatFetch(result)))),
            Ui.button(
                "Load bytes",
                () ->
                    feedback
                        .get()
                        .replace(load ->
                            load.fetchBytes("/bytes.bin", result -> status = formatFetch(result)))),
            Ui.button(
                "Load missing bytes",
                () ->
                    feedback
                        .get()
                        .replace(load ->
                            load.fetchBytes("/missing", result -> status = formatFetch(result)))),
            Ui.button("Close services root", root::close))
        .child(Live.effect("feedback", feedback))
        .child(width)
        .child(
            Elements.p()
                .id(end)
                .mt(CssLength.dvh(150))
                .scrollMarginBlockEnd(CssLength.rem(2))
                .text("The end of the services"))
        .child(Elements.div().blockSize(CssLength.dvh(50)));
  }

  private static String formatFetch(FetchResult<?> result) {
    return switch (result) {
      case FetchResult.Ok<?> ok when ok.body() instanceof byte[] bytes ->
          "Loaded %d bytes, CRC-32 %s".formatted(bytes.length, checksum(bytes));
      case FetchResult.Ok<?> ok -> "Loaded: " + ok.body();
      case FetchResult.HttpError<?> error -> "Failed with HTTP " + error.status();
      case FetchResult.NetworkError<?> error -> "Failed: " + error.message();
    };
  }

  /// Adds the bytes in the three ways that a `CRC32` takes them.
  private static String checksum(byte[] bytes) {
    var half = bytes.length / 2;
    var checksum = new CRC32();
    checksum.update(bytes[0]);
    checksum.update(bytes, 1, half - 1);
    checksum.update(ByteBuffer.wrap(bytes, half, bytes.length - half));
    return HexFormat.of().toHexDigits((int) checksum.getValue());
  }
}
