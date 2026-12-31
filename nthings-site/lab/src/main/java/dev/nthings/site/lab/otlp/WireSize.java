package dev.nthings.site.lab.otlp;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera;
import module dev.nthings.tessera.browser;

import dev.nthings.otlp4j.codec.ExportRequests;
import dev.nthings.otlp4j.core.signal.Payload;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.design.Look;

/// One snapshot for the entire delivery. The wire table and the worker read the same bytes.
/// Changing span keeps the snapshot. A further delivery replaces it, including any running job.
final class WireSize {
  final TracesData delivery;
  final byte[] request;
  private int gzip;

  WireSize(TracesData delivery) {
    this.delivery = delivery;
    request = ExportRequests.bytes(Payload.of(delivery)).toByteArray();
  }

  Content summary(String trace) {
    var card =
        div()
            .attr("class", "transport")
            .grid()
            .gap(rem(.375))
            .mt(rem(.75))
            .p(rem(.875))
            .bg(Look.PACKAGE)
            .tabularNums();
    var raw = request.length;
    var label =
        div(strong(raw + " B protobuf"), span(description(raw)).textColor(Tokens.TEXT_MUTED))
            .flex()
            .flexWrap()
            .justifyBetween()
            .gap(rem(.5))
            .role(Role.STATUS);
    card.child(label);
    if (gzip > 0) {
      card.child(
          div(div()
                  .blockSize(pct(100))
                  .bg(Look.TRACE)
                  .live(s -> s.inlineSize(pct(Math.min(100, 100.0 * gzip / raw)))))
              .ariaHidden(true)
              .blockSize(px(5))
              .bg(Look.PACKAGE_EDGE));
    }
    card.child(
        p(delivery.spanCount()
                + (delivery.spanCount() == 1 ? " delivered span" : " delivered spans")
                + " encoded as one request. Headers excluded.")
            .attr("class", "nothing"));
    if (gzip != 0) return card;
    return Live.when(
        () -> card,
        _ ->
            LiveElement.of(card)
                .child(Live.effect(trace + "-" + delivery.spanCount(), this::measure)));
  }

  private String description(int raw) {
    if (gzip == 0) return "Measuring gzip…";
    if (gzip < 0) return "Gzip unavailable";
    var change = Math.round(100.0 * (raw - gzip) / raw);
    return gzip
        + " B gzip · "
        + (change == 0
            ? "similar size"
            : Math.abs(change) + (change > 0 ? "% smaller" : "% larger"));
  }

  private void measure(BrowserServices owner) {
    var worker =
        owner.worker(
            "otlp-size",
            event -> {
              gzip =
                  switch (event) {
                    case WorkerEvent.Text(String value) when !value.equals("unavailable") ->
                        Integer.parseInt(value);
                    default -> -1;
                  };
            });
    worker.send(request);
  }
}
