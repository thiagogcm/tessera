package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Resource;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.*;

/// One immutable sent snapshot. Gateway state changes never alter this clock or reorder its rows.
final class TraceIndex {
  record Row(Span span, Resource resource, String service, int depth) {}

  record Edge(String caller, String service) {}

  record Call(Edge edge, String first, int count) {}

  private record Visit(Span span, int depth) {}

  final TracesData sent;
  final IntervalSeries<Row> series;
  final TimeWindow full;
  final List<Call> calls;
  final int duplicates;

  TraceIndex(TracesData sent) {
    this.sent = sent;
    var resources = new HashMap<String, Resource>();
    var spans = new ArrayList<Span>();
    for (var group : sent.resourceSpans()) {
      for (var scope : group.scopeSpans()) {
        for (var span : scope.spans()) {
          if (resources.putIfAbsent(span.spanId(), group.resource()) == null) {
            spans.add(span);
          }
        }
      }
    }
    duplicates = sent.spanCount() - spans.size();
    spans.sort(Comparator.comparingLong(Span::startEpochNanos).thenComparing(Span::spanId));
    long origin = spans.getFirst().startEpochNanos();
    var children = new HashMap<String, List<Span>>();
    for (var span : spans) {
      children.computeIfAbsent(span.parentSpanId(), _ -> new ArrayList<>()).add(span);
    }
    var ordered = new ArrayList<Interval<Row>>();
    var seen = new HashSet<String>();
    var stack = new ArrayDeque<Visit>();
    // Real roots first, then orphans, then any disconnected cycle. Never recurse on input.
    var seeds = new ArrayList<>(children.getOrDefault("", List.of()));
    for (var span : spans) {
      if (!span.parentSpanId().isEmpty() && !resources.containsKey(span.parentSpanId())) {
        seeds.add(span);
      }
    }
    seeds.addAll(spans);
    for (var seed : seeds) {
      if (seen.contains(seed.spanId())) {
        continue;
      }
      stack.push(new Visit(seed, 0));
      while (!stack.isEmpty()) {
        var visit = stack.pop();
        var span = visit.span();
        if (!seen.add(span.spanId())) {
          continue;
        }
        var resource = resources.get(span.spanId());
        var name = resource.attributes().getString("service.name");
        var row = new Row(span, resource, name == null ? "unknown" : name, visit.depth());
        ordered.add(
            new Interval<>(
                span.spanId(),
                span.startEpochNanos() - origin,
                span.endEpochNanos() - origin,
                row));
        for (var child : children.getOrDefault(span.spanId(), List.of()).reversed()) {
          stack.push(new Visit(child, visit.depth() + 1));
        }
      }
    }
    series = new IntervalSeries<>(ordered);
    full =
        new TimeWindow(
            0, Math.max(1, ordered.stream().mapToLong(Interval::end).max().orElseThrow()));
    var edges = new LinkedHashMap<Edge, Call>();
    for (var item : ordered) {
      var row = item.value();
      var source = parent(item).map(p -> p.value().service()).orElse("");
      if (!source.equals(row.service())) {
        var edge = new Edge(source, row.service());
        edges.compute(
            edge,
            (_, prior) ->
                prior == null
                    ? new Call(edge, item.key(), 1)
                    : new Call(edge, prior.first(), prior.count() + 1));
      }
    }
    calls = List.copyOf(edges.values());
  }

  Optional<Interval<Row>> parent(Interval<Row> item) {
    return series
        .find(item.value().span().parentSpanId())
        .filter(p -> p.value().depth() < item.value().depth());
  }
}
