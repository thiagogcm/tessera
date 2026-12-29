package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.site.lab.BenchFrame.column;
import static dev.nthings.site.lab.BenchFrame.scroller;
import static dev.nthings.tessera.core.Elements.*;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.nthings.otlp4j.codec.ExportRequests;
import dev.nthings.otlp4j.core.signal.Payload;
import dev.nthings.otlp4j.model.AttributeValue;
import dev.nthings.otlp4j.model.Attributes;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// One trace: its spans as a waterfall, and the selected span as it was sent and as the backend got
/// it, or as the bytes that brought it there.
///
/// @param plot inspection state shared across deliveries of this trace
record TraceView(
    Journey journey,
    TracePlot plot,
    boolean bytes,
    Wiring wiring,
    Consumer<Boolean> showBytes,
    boolean expired) {

  IntoElement markup() {
    var item = plot.selected();
    var selected = item.value().span();
    var heading = div(h3(journey.root().name()), p(story())).attr("class", "story");
    if (wiring == Wiring.INERT) {
      heading.child(
          p("Recorded checkout. Start Java to inspect a new run, including this page load."));
    }
    if (expired) {
      heading.child(p("This trace left recent history. The inspector keeps following it."));
    }
    var received = journey.received();
    var count = received == null ? 0 : received.spanCount();
    var fraction = Math.round(1000 * plot.index.full.fraction(item.duration())) / 10.0;
    var details =
        div(
                h4(selected.name()),
                small(
                        item.value().service()
                            + " · "
                            + selected.kind()
                            + " · "
                            + TracePlot.at(item.start())
                            + " – "
                            + TracePlot.at(item.end())
                            + " · "
                            + fraction
                            + "% of trace time")
                    .tabularNums())
            .role(Role.STATUS);
    var pending = journey.pendingSpans();
    if (!pending.isEmpty()) {
      details.child(
          small(pending.contains(item.key()) ? "Awaiting this span" : "Span delivered").block());
    }
    return fragment(
        heading,
        small(count + " of " + journey.sent().spanCount() + " spans delivered")
            .role(Role.STATUS)
            .tabularNums(),
        plot.chart(wiring, pending),
        div(
                details,
                div(
                        wiring.button(
                            choice("Attributes").ariaPressed(!bytes),
                            () -> showBytes.accept(false)),
                        wiring.button(
                            choice("OTLP bytes").ariaPressed(bytes), () -> showBytes.accept(true)))
                    .attr("class", "tabs"))
            .attr("class", "head"),
        plot.inspect(journey, bytes, () -> bytes ? wire(selected) : attributes(selected)));
  }

  /// What happened to the trace, in a sentence.
  private String story() {
    var rule =
        switch (journey.rule()) {
          case Settings.ERRORS_RULE -> "because it has an error";
          case Settings.SLOW_RULE -> "because it took a second or longer";
          case Settings.PAGE_RULE -> "because it is your own page";
          default -> "as part of the share it keeps of all others";
        };
    return switch (journey.state()) {
      case SENT -> "On its way into the gateway.";
      case REFUSED -> "The gateway had no room for it, so the shop would send it again.";
      case FILTERED -> "The filter dropped it, because a monitor sent it and no customer.";
      case HELD -> "The sampler holds it, in case more of its spans arrive.";
      case DROPPED -> "No rule of the sampler kept it, and it was not in the share of the others.";
      case QUEUED -> "The sampler kept it, " + rule + ". It waits for the backend.";
      case PARTIAL ->
          "The sampler kept it, "
              + rule
              + ". "
              + requests(journey.requests())
              + " carried part of the trace. Waiting for the remaining spans.";
      case DELIVERED ->
          "The sampler kept it, " + rule + ". " + requests(journey.requests()) + " delivered it.";
    };
  }

  private static String requests(List<Integer> numbers) {
    var names = numbers.stream().map(String::valueOf).toList();
    var last = names.getLast();
    return names.size() == 1
        ? "Request " + last
        : "Requests " + String.join(", ", names.subList(0, names.size() - 1)) + " and " + last;
  }

  static String time(Duration duration) {
    var nanos = duration.toNanos();
    if (nanos == 0) {
      return "0 ms";
    }
    if (nanos < 1000) {
      return nanos + " ns";
    }
    if (nanos < 100_000) {
      return Math.round(nanos / 100.0) / 10.0 + " µs";
    }
    var millis = nanos / 1e6;
    if (millis >= 1000) {
      return Math.round(millis / 10) / 100.0 + " s";
    }
    return (millis >= 10 ? Math.round(millis) + "" : Math.round(millis * 10) / 10.0 + "") + " ms";
  }

  // --- The selected span --------------------------------------------------------------------

  private @Nullable Span arrived(Span sent) {
    var received = journey.received();
    return received == null
        ? null
        : received.spans().stream()
            .filter(each -> each.spanId().equals(sent.spanId()))
            .findFirst()
            .orElse(null);
  }

  private IntoElement attributes(Span sent) {
    var arrived = arrived(sent);
    var before = plot.selected().value().resource().attributes();
    var received = journey.received();
    var after =
        received == null || arrived == null
            ? Attributes.empty()
            : Journey.resource(received, arrived).attributes();
    var body = tbody();
    rows(body, before, arrived == null ? null : after);
    rows(body, sent.attributes(), arrived == null ? null : arrived.attributes());
    if (!sent.status().message().isEmpty()) {
      row(
          body,
          "status",
          sent.status().message(),
          arrived == null ? null : arrived.status().message());
    }
    return scroller(
        "Attributes of " + sent.name(),
        table(thead(tr(column("Attribute"), column("Sent"), column("Delivered"))), body));
  }

  private static void rows(TagElement body, Attributes sent, @Nullable Attributes arrived) {
    var keys = new TreeSet<>(sent.keys());
    if (arrived != null) {
      keys.addAll(arrived.keys());
    }
    for (var key : keys) {
      row(body, key, plain(sent.get(key)), arrived == null ? null : plain(arrived.get(key)));
    }
  }

  private static void row(TagElement body, String key, String sent, @Nullable String arrived) {
    var changed = arrived != null && !arrived.equals(sent);
    body.child(
        tr(
            th(key).attr("scope", "row"),
            td(changed ? del(sent) : text(sent)),
            td(arrived == null ? text("\u2013") : changed ? strong(arrived) : text(arrived))));
  }

  private static String plain(@Nullable AttributeValue value) {
    return switch (value) {
      case null -> "";
      case AttributeValue.StringValue(var text) -> text;
      case AttributeValue.LongValue(var number) -> Long.toString(number);
      default -> value.toString();
    };
  }

  /// The fields of the request that led to `selected`, which other spans leave out.
  private IntoElement wire(Span selected) {
    var received = journey.received();
    if (received == null) {
      return p("No request has carried this trace, so there are no bytes to show.")
          .attr("class", "nothing");
    }
    if (arrived(selected) == null) {
      return p("This span has not reached the backend yet.").attr("class", "nothing");
    }
    var request = request(received);
    var fields =
        WireFields.read(
            request,
            ExportTraceServiceRequest.getDescriptor(),
            io.opentelemetry.proto.trace.v1.Span.getDescriptor(),
            message -> !holds(message, selected.spanId()));
    var body = tbody();
    for (var field : fields) {
      body.child(
          tr(
              td(HexFormat.of().toHexDigits((short) field.offset())),
              td(field.bytes() + (field.more() > 0 ? " \u2026" : "")),
              th(field.name())
                  .attr("scope", "row")
                  .attr("class", "depth" + Math.min(field.depth(), 6)),
              td(field.folded() ? "another span, " + field.value() : field.value())));
    }
    var position = ScrollTimeline.named("fields");
    var progress =
        Keyframes.named("field-position")
            .start(s -> s.transform(Transform.scaleX(0)))
            .end(s -> s.transform(Transform.scaleX(1)));
    return div(
            p(request.length + " bytes when the delivered spans are encoded together.")
                .attr("class", "nothing"),
            div()
                .attr("class", "read-position")
                .ariaHidden(true)
                .bg(Look.TRACE)
                .blockSize(CssLength.px(3))
                .transformOrigin(TransformOrigin.LEFT)
                .transform(Transform.scaleX(0))
                .animation(
                    Animation.scrollProgress(progress, position).fill(Animation.Fill.FORWARDS)),
            scroller(
                    "Fields of the request",
                    table(
                        thead(
                            tr(
                                column("Offset"),
                                column("Bytes"),
                                column("Field"),
                                column("Value"))),
                        body))
                .attr("class", "sideways bytes")
                .scrollTimeline(position, TimelineAxis.BLOCK))
        .timelineScope(position);
  }

  private static byte[] request(TracesData trace) {
    return ExportRequests.bytes(Payload.of(trace)).toByteArray();
  }

  private static boolean holds(byte[] message, String spanId) {
    try {
      var id = io.opentelemetry.proto.trace.v1.Span.parseFrom(message).getSpanId();
      return HexFormat.of().formatHex(id.toByteArray()).equals(spanId);
    } catch (InvalidProtocolBufferException broken) {
      throw new IllegalStateException("The gateway wrote a span that cannot be read", broken);
    }
  }
}
