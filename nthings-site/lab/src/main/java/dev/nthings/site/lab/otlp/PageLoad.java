package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Attributes;
import dev.nthings.otlp4j.model.InstrumentationScope;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.graalvm.webimage.api.JS;

/// The visitor's own page as traces, from the times the browser keeps about it. They stay in the
/// page like everything else on the bench.
final class PageLoad {
  static final String SERVICE = "your-browser";

  private static final InstrumentationScope SCOPE =
      InstrumentationScope.of("performance-timeline", "2");

  /// Something the browser recorded, in milliseconds since the page began to load.
  ///
  /// @param kind `page` for the document, `step` for a step of its request, or `file`
  /// @param size the bytes that were transferred
  /// @param length the bytes after decompression
  record Entry(String kind, String name, double start, double end, long size, long length) {
    static Entry of(String line) {
      var fields = line.split("\t", -1);
      return new Entry(
          fields[0],
          fields[1],
          Double.parseDouble(fields[2]),
          Double.parseDouble(fields[3]),
          Math.round(Double.parseDouble(fields[4])),
          Math.round(Double.parseDouble(fields[5])));
    }
  }

  private PageLoad() {}

  /// The traces of this page: its load, and the start of the Java that makes them.
  static List<TracesData> read(RandomGenerator random) {
    return traces(entries().lines().map(Entry::of).toList(), origin(), now(), random);
  }

  /// @param origin when the page began to load, in milliseconds since the epoch
  /// @param now milliseconds after `origin`
  static List<TracesData> traces(
      List<Entry> entries, double origin, double now, RandomGenerator random) {
    var page = entries.stream().filter(entry -> entry.kind().equals("page")).findFirst();
    var image =
        entries.stream()
            .filter(entry -> entry.name().endsWith(".wasm"))
            .reduce((_, last) -> last)
            .orElse(null);
    var traces = new ArrayList<TracesData>();
    if (page.isPresent()) {
      var load = page.get();
      var parts =
          entries.stream().filter(entry -> entry != load && entry.start() < load.end()).toList();
      traces.add(trace("GET " + load.name(), load, parts, origin, random));
    }
    if (image != null) {
      var start = new Entry("start", "Start Java", image.start(), now, 0, 0);
      var parts = new ArrayList<Entry>();
      parts.add(image);
      if (image.end() < now) {
        parts.add(new Entry("step", "compile and run main", image.end(), now, 0, 0));
      }
      traces.add(trace(start.name(), start, parts, origin, random));
    }
    return traces;
  }

  private static TracesData trace(
      String name, Entry root, List<Entry> parts, double origin, RandomGenerator random) {
    var traceId = id(random) + id(random);
    var rootId = id(random);
    var spans = new ArrayList<Span>();
    spans.add(span(traceId, rootId, "", name, root, origin));
    for (var part : parts) {
      var file = part.kind().equals("file");
      spans.add(
          span(traceId, id(random), rootId, file ? file(part.name()) : part.name(), part, origin));
    }
    return Shop.traces(Map.of(SERVICE, spans), SCOPE);
  }

  private static Span span(
      String traceId, String id, String parent, String name, Entry entry, double origin) {
    var attributes = Attributes.builder();
    if (!entry.kind().equals("step") && !entry.kind().equals("start")) {
      attributes.put("url.path", entry.name());
      attributes.put("http.response.transfer_size", entry.size());
      attributes.put("http.response.body.size", entry.length());
    }
    return Span.builder()
        .traceId(traceId)
        .spanId(id)
        .parentSpanId(parent)
        .name(name)
        .kind(Span.Kind.CLIENT)
        .startEpochNanos(nanos(origin + entry.start()))
        .endEpochNanos(nanos(origin + Math.max(entry.start(), entry.end())))
        .attributes(attributes.build())
        .build();
  }

  private static String file(String path) {
    var name = path.substring(path.lastIndexOf('/') + 1);
    // A published file is named by its digest, of which the start is enough, as in Git.
    return name.isEmpty() ? path : name.replaceFirst("([0-9a-f]{7})[0-9a-f]{9,}", "$1");
  }

  private static String id(RandomGenerator random) {
    return HexFormat.of().toHexDigits(random.nextLong() | 1);
  }

  private static long nanos(double millis) {
    return Math.round(millis * 1000) * 1000;
  }

  // --- The browser --------------------------------------------------------------------------

  /// One line for each entry: kind, name, start, end, transferred and decoded bytes.
  @JS.Coerce
  @JS(
      """
      const lines = [];
      const add = (...fields) => lines.push(fields.join("\\t"));
      const path = url => new URL(url, location.href).pathname;
      for (const page of performance.getEntriesByType("navigation")) {
        const end = page.loadEventEnd || performance.now();
        add("page", path(page.name), 0, end, page.transferSize, page.decodedBodySize);
        const steps = [
          ["look up the address", page.domainLookupStart, page.domainLookupEnd],
          ["connect", page.connectStart, page.connectEnd],
          ["wait for the first byte", page.requestStart, page.responseStart],
          ["receive the page", page.responseStart, page.responseEnd],
          ["build the document", page.responseEnd, page.domContentLoadedEventEnd],
        ];
        for (const [name, from, to] of steps) {
          if (to > from) add("step", name, from, to, 0, 0);
        }
      }
      for (const file of performance.getEntriesByType("resource")) {
        if (new URL(file.name).origin === location.origin) {
          add("file", path(file.name), file.startTime, file.responseEnd, file.transferSize, file.decodedBodySize);
        }
      }
      return lines.join("\\n");
      """)
  private static native String entries();

  @JS.Coerce
  @JS("return performance.timeOrigin;")
  private static native double origin();

  @JS.Coerce
  @JS("return performance.now();")
  private static native double now();
}
