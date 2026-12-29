package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Resource;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// A trace on its way through the gateway.
///
/// @param rule the rule of the sampler that decided about it, or an empty string
/// @param received what the backend has decoded of it so far
/// @param requests the numbers of the requests that brought it. The queue divides what is too large
///   for one request, so the services of a trace may arrive apart.
record Journey(
    TracesData sent,
    State state,
    String rule,
    @Nullable TracesData received,
    List<Integer> requests) {

  enum State {
    SENT("Sent"),
    REFUSED("Refused"),
    FILTERED("Filtered out"),
    HELD("Held"),
    DROPPED("Not sampled"),
    QUEUED("Queued"),
    PARTIAL("Partial"),
    DELIVERED("Delivered");

    final String label;

    State(String label) {
      this.label = label;
    }
  }

  static Journey of(TracesData sent) {
    return new Journey(sent, State.SENT, "", null, List.of());
  }

  Journey in(State state) {
    return new Journey(sent, state, rule, received, requests);
  }

  Journey decided(boolean kept, String rule) {
    return new Journey(sent, kept ? State.QUEUED : State.DROPPED, rule, received, requests);
  }

  /// Adds the spans that `request` brought. The trace is delivered with its last span.
  Journey arrived(TracesData part, int request) {
    var all =
        received == null
            ? part
            : new TracesData(
                Stream.concat(received.resourceSpans().stream(), part.resourceSpans().stream())
                    .toList());
    return new Journey(
        sent,
        all.spanCount() < sent.spanCount() ? State.PARTIAL : State.DELIVERED,
        rule,
        all,
        Stream.concat(requests.stream(), Stream.of(request)).toList());
  }

  /// Mark missing rows only once delivery has begun. Unsampled traces never have a pending row.
  Set<String> pendingSpans() {
    if (state != State.PARTIAL || received == null) return Set.of();
    var missing = new HashSet<String>();
    sent.forEachSpan(span -> missing.add(span.spanId()));
    received.forEachSpan(span -> missing.remove(span.spanId()));
    return missing;
  }

  static String id(TracesData trace) {
    return trace.spans().getFirst().traceId();
  }

  String id() {
    return id(sent);
  }

  Span root() {
    return sent.spans().stream()
        .filter(span -> span.parentSpanId().isEmpty())
        .findFirst()
        .orElseGet(() -> sent.spans().getFirst());
  }

  Duration duration() {
    return root().duration();
  }

  boolean failed() {
    return root().status().code() == Span.Status.Code.ERROR;
  }

  /// What recorded `span`, whose attributes count for all of its spans.
  static Resource resource(TracesData trace, Span span) {
    return trace.resourceSpans().stream()
        .filter(
            group -> group.scopeSpans().stream().anyMatch(scope -> scope.spans().contains(span)))
        .findFirst()
        .map(TracesData.ResourceSpans::resource)
        .orElse(Resource.EMPTY);
  }

  /// The service that recorded `span`.
  static String service(TracesData trace, Span span) {
    var name = resource(trace, span).attributes().getString("service.name");
    return name == null ? "" : name;
  }
}
