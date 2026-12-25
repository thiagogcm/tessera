package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.site.lab.BenchFrame.scroller;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.nthings.otlp4j.codec.ExportRequests;
import dev.nthings.otlp4j.core.signal.Payload;
import dev.nthings.otlp4j.model.AttributeValue;
import dev.nthings.otlp4j.model.Attributes;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.lab.Wiring;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// One trace: its spans as a waterfall, and the selected span as it was sent and as the backend got
/// it, or as the bytes that brought it there.
///
/// @param span the id of the selected span, or an empty string for the first one
/// @param bytes whether to show the bytes of the request instead of the attributes
record TraceView(
    Journey journey,
    String selection,
    boolean bytes,
    Wiring wiring,
    Consumer<String> selectSpan,
    Consumer<Boolean> showBytes) {

  private record Row(Span span, int depth) {}

  IntoElement markup() {
    var rows = rows();
    var selected =
        rows.stream()
            .map(Row::span)
            .filter(each -> each.spanId().equals(selection))
            .findFirst()
            .orElseGet(() -> rows.getFirst().span());
    return fragment(
        div(h3(journey.root().name()), p(story())).attr("class", "story"),
        waterfall(rows, selected),
        div(
                h4(selected.name()),
                div(
                        wiring.button(
                            choice("Attributes").ariaPressed(!bytes),
                            () -> showBytes.accept(false)),
                        wiring.button(
                            choice("OTLP bytes").ariaPressed(bytes), () -> showBytes.accept(true)))
                    .attr("class", "tabs"))
            .attr("class", "head"),
        bytes ? wire(selected) : attributes(selected));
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

  // --- Waterfall ----------------------------------------------------------------------------

  /// The spans, each below its parent.
  private List<Row> rows() {
    var spans = new ArrayList<>(journey.sent().spans());
    spans.sort(Comparator.comparingLong(Span::startEpochNanos));
    var rows = new ArrayList<Row>();
    below("", 0, spans, rows);
    return rows;
  }

  private static void below(String parent, int depth, List<Span> spans, List<Row> rows) {
    for (var span : spans) {
      if (span.parentSpanId().equals(parent)) {
        rows.add(new Row(span, depth));
        below(span.spanId(), depth + 1, spans, rows);
      }
    }
  }

  private IntoElement waterfall(List<Row> rows, Span selected) {
    var start = rows.stream().mapToLong(row -> row.span().startEpochNanos()).min().orElse(0);
    var end = rows.stream().mapToLong(row -> row.span().endEpochNanos()).max().orElse(1);
    var length = Math.max(1, end - start);
    return ol().attr("class", "waterfall")
        .ariaLabel("Spans")
        .children(
            rows.stream()
                .map(row ->
                    li(bar(row, start, length, row.span() == selected)).key(row.span().spanId()))
                .toList());
  }

  private IntoElement bar(Row row, long start, long length, boolean selected) {
    var span = row.span();
    var from = 100.0 * (span.startEpochNanos() - start) / length;
    var width = 100.0 * (span.endEpochNanos() - span.startEpochNanos()) / length;
    var failed = span.status().code() == Span.Status.Code.ERROR;
    var control =
        choice("")
            .children(
                span(
                        span(span.name()).attr("class", "name"),
                        span(Journey.service(journey.sent(), span)).attr("class", "service"))
                    .attr("class", "label depth" + Math.min(row.depth(), 4)),
                span(span()
                        .attr("class", failed ? "bar failed" : "bar")
                        .live(s -> s.insetInlineStart(pct(from)).inlineSize(pct(width))))
                    .attr("class", "track")
                    .ariaHidden(true),
                span(failed ? "Error, " + time(span.duration()) : time(span.duration()))
                    .attr("class", failed ? "time failed" : "time"));
    if (selected) {
      control.ariaCurrent(AriaCurrent.TRUE);
    }
    return wiring.button(control, () -> selectSpan.accept(span.spanId()));
  }

  static String time(Duration duration) {
    var millis = duration.toNanos() / 1e6;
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
    var before = Station.resource(journey.sent(), sent).attributes();
    var received = journey.received();
    var after =
        received == null || arrived == null
            ? Attributes.empty()
            : Station.resource(received, arrived).attributes();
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

  private static TagElement column(String name) {
    return th(name).attr("scope", "col");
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
    return fragment(
        p("This trace takes " + request.length + " bytes in a request.").attr("class", "nothing"),
        scroller(
                "Fields of the request",
                table(
                    thead(tr(column("Offset"), column("Bytes"), column("Field"), column("Value"))),
                    body))
            .attr("class", "sideways bytes"));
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
