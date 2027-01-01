package dev.nthings.site.lab.otlp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.google.protobuf.ByteString;
import io.opentelemetry.proto.collector.trace.v1.ExportTraceServiceRequest;
import io.opentelemetry.proto.trace.v1.ResourceSpans;
import io.opentelemetry.proto.trace.v1.ScopeSpans;
import io.opentelemetry.proto.trace.v1.Span;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Fields of an OTLP request")
class WireFieldsTest {
  private static final Span SPAN =
      Span.newBuilder()
          .setTraceId(ByteString.fromHex("000102030405060708090a0b0c0d0e0f"))
          .setName("GET /")
          .setKind(Span.SpanKind.SPAN_KIND_SERVER)
          .setStartTimeUnixNano(1_800_000_000_000_000_000L)
          .build();

  private static List<WireFields.Field> read(boolean folded, Span... spans) {
    var scope = ScopeSpans.newBuilder().addAllSpans(List.of(spans));
    var request =
        ExportTraceServiceRequest.newBuilder()
            .addResourceSpans(ResourceSpans.newBuilder().addScopeSpans(scope))
            .build();
    return WireFields.read(
        request.toByteArray(),
        ExportTraceServiceRequest.getDescriptor(),
        Span.getDescriptor(),
        _ -> folded);
  }

  @Test
  void namesEveryFieldAndReadsItsValue() {
    assertThat(read(false, SPAN))
        .extracting(WireFields.Field::depth, WireFields.Field::name, WireFields.Field::value)
        .containsExactly(
            tuple(0, "resource_spans", SPAN.getSerializedSize() + 4 + " bytes"),
            tuple(1, "scope_spans", SPAN.getSerializedSize() + 2 + " bytes"),
            tuple(2, "spans", SPAN.getSerializedSize() + " bytes"),
            tuple(3, "trace_id", "000102030405060708090a0b0c0d0e0f"),
            tuple(3, "name", "\"GET /\""),
            tuple(3, "kind", "SPAN_KIND_SERVER"),
            tuple(3, "start_time_unix_nano", "1800000000000000000"));
  }

  @Test
  void showsTheFirstBytesAndCountsTheOthers() {
    var id = read(false, SPAN).get(3);
    assertThat(id.offset()).isEqualTo(6);
    assertThat(id.bytes()).isEqualTo("0A 10 00 01 02 03 04 05 06 07");
    assertThat(id.more()).isEqualTo(8);
  }

  @Test
  void continuesAfterAFoldedSpan() {
    assertThat(read(true, SPAN, SPAN))
        .filteredOn(WireFields.Field::folded)
        .extracting(WireFields.Field::name, WireFields.Field::depth)
        .containsExactly(tuple("spans", 2), tuple("spans", 2));
  }
}
