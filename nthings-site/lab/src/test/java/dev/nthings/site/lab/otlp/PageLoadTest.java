package dev.nthings.site.lab.otlp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.SpanId;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Traces of a page load")
class PageLoadTest {
  private static final PageLoad.Entry PAGE =
      PageLoad.Entry.of("page\t/projects/\t0\t300.5\t9000\t30000");
  private static final PageLoad.Entry CONNECT = PageLoad.Entry.of("step\tconnect\t1\t20\t0\t0");
  private static final PageLoad.Entry IMAGE =
      PageLoad.Entry.of("file\t/lab/otlp.0123456789abcdef.js.wasm\t1000\t1400\t6000000\t15000000");

  @Test
  void hasOneTraceForThePageAndOneForJava() {
    var traces =
        PageLoad.traces(List.of(PAGE, CONNECT, IMAGE), 1_800_000_000_000.0, 1600, new Random(1));

    assertThat(traces).hasSize(2);
    assertThat(traces.getFirst().spans())
        .extracting(Span::name)
        .containsExactly("GET /projects/", "connect");
    assertThat(traces.getLast().spans())
        .extracting(Span::name)
        .containsExactly("Start Java", "otlp.0123456.js.wasm", "compile and run main");
    assertThat(traces)
        .allSatisfy(trace -> {
          var root = trace.spans().getFirst();
          assertThat(root.parentSpanId()).isEqualTo(SpanId.NONE);
          assertThat(trace.spans().subList(1, trace.spanCount()))
              .allMatch(span -> span.parentSpanId().equals(root.spanId()))
              .allMatch(span -> span.traceId().equals(root.traceId()));
        });
    assertThat(traces.getFirst().spans().getFirst().duration()).hasNanos(300_500_000);
  }

  @Test
  void hasNoTraceForWhatTheBrowserDidNotRecord() {
    assertThat(PageLoad.traces(List.of(), 0, 10, new Random(1))).isEmpty();
  }
}
