package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Attributes;
import dev.nthings.otlp4j.model.InstrumentationScope;
import dev.nthings.otlp4j.model.Resource;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TracesData;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.random.RandomGenerator;

/// A made-up shop. An order passes through three of its services, and a monitor probes it.
final class Shop {
  static final String MONITOR = "synthetic-monitor";
  static final String USER = "enduser.id";

  /// What can happen in the shop.
  enum Event {
    ORDER,
    /// The payment service refuses the card, so the spans up to the root carry an error.
    DECLINED,
    /// The stock service waits for a lock in its database.
    SLOW,
    PROBE
  }

  private static final InstrumentationScope SCOPE = InstrumentationScope.of("shop", "1.0.0");
  private static final long MILLI = 1_000_000;

  private final RandomGenerator random;
  private final LongSupplier clock;

  /// `clock` gives the end of each trace, in nanoseconds since the epoch.
  Shop(RandomGenerator random, LongSupplier clock) {
    this.random = random;
    this.clock = clock;
  }

  /// What a shop with some trouble would do next.
  Event any() {
    var roll = random.nextInt(100);
    return roll < 8
        ? Event.DECLINED
        : roll < 14 ? Event.SLOW : roll < 26 ? Event.PROBE : Event.ORDER;
  }

  TracesData trace(Event event) {
    return switch (event) {
      case PROBE -> probe();
      case ORDER, DECLINED, SLOW -> order(event);
    };
  }

  private TracesData probe() {
    var trace = new Draft(HexFormat.of().toHexDigits(random.nextLong()) + spanId());
    var took = millis(1, 4);
    trace.span(MONITOR, "", "GET /health", Span.Kind.SERVER, 0, took, Attributes.empty(), true);
    return trace.ending(took);
  }

  private TracesData order(Event event) {
    var declined = event == Event.DECLINED;
    var trace = new Draft(HexFormat.of().toHexDigits(random.nextLong()) + spanId());
    // Every caller spends some time of its own around the call it makes.
    var lock = event == Event.SLOW ? millis(1200, 2600) : millis(4, 24);
    var reserve = millis(4, 12);
    var reserved = reserve + lock + millis(4, 10);
    var charge = reserved + millis(3, 9);
    var bank = millis(30, 130);
    var charged = charge + bank + millis(6, 14);
    var end = charged + millis(4, 12);

    var root =
        trace.span(
            "checkout",
            "",
            "POST /checkout",
            Span.Kind.SERVER,
            0,
            end,
            Attributes.builder()
                .put("http.request.method", "POST")
                .put("http.response.status_code", declined ? 402 : 201)
                .put(USER, "user-" + random.nextInt(100, 1000) + "@example.com")
                .build(),
            !declined);
    var asks =
        trace.span(
            "checkout",
            root,
            "POST /reserve",
            Span.Kind.CLIENT,
            reserve - 2 * MILLI,
            reserved,
            Attributes.empty(),
            true);
    var stock =
        trace.span(
            "stock",
            asks,
            "POST /reserve",
            Span.Kind.SERVER,
            reserve,
            reserved - MILLI,
            Attributes.builder().put("shop.items", random.nextInt(1, 6)).build(),
            true);
    trace.span(
        "stock",
        stock,
        "SELECT stock FOR UPDATE",
        Span.Kind.CLIENT,
        reserve + MILLI,
        reserve + MILLI + lock,
        Attributes.of("db.system.name", "postgresql"),
        true);
    var pays =
        trace.span(
            "checkout",
            root,
            "POST /charge",
            Span.Kind.CLIENT,
            charge - 2 * MILLI,
            charged,
            Attributes.empty(),
            !declined);
    var payment =
        trace.span(
            "payment",
            pays,
            "POST /charge",
            Span.Kind.SERVER,
            charge,
            charged - MILLI,
            Attributes.builder()
                .put("http.response.status_code", declined ? 402 : 200)
                .put(USER, "user-" + random.nextInt(100, 1000) + "@example.com")
                .build(),
            !declined);
    trace.span(
        "payment",
        payment,
        "authorize card",
        Span.Kind.CLIENT,
        charge + 2 * MILLI,
        charge + 2 * MILLI + bank,
        Attributes.of("server.address", "bank.example"),
        !declined);
    return trace.ending(end);
  }

  /// A trace while its spans are added, with times that count from its start.
  private final class Draft {
    private record Part(String service, Span.Builder span, long start, long end) {}

    private final String traceId;
    private final List<Part> parts = new ArrayList<>();

    Draft(String traceId) {
      this.traceId = traceId;
    }

    /// Adds a span and returns its id. A span that is not `fine` carries the error of a refused
    /// card.
    String span(
        String service,
        String parent,
        String name,
        Span.Kind kind,
        long start,
        long end,
        Attributes attributes,
        boolean fine) {
      var id = spanId();
      var span =
          Span.builder()
              .traceId(traceId)
              .spanId(id)
              .parentSpanId(parent)
              .name(name)
              .kind(kind)
              .attributes(attributes)
              .status(fine ? Span.Status.UNSET : Span.Status.error("card declined"));
      parts.add(new Part(service, span, start, end));
      return id;
    }

    /// The trace, whose last span ends now, `length` after its first one started.
    TracesData ending(long length) {
      var origin = clock.getAsLong() - length;
      Map<String, List<Span>> services = new LinkedHashMap<>();
      for (var part : parts) {
        services
            .computeIfAbsent(part.service(), _ -> new ArrayList<>())
            .add(
                part.span()
                    .startEpochNanos(origin + part.start())
                    .endEpochNanos(origin + part.end())
                    .build());
      }
      return traces(services, SCOPE);
    }
  }

  /// Spans under the services that recorded them.
  static TracesData traces(Map<String, List<Span>> services, InstrumentationScope scope) {
    return new TracesData(
        services.entrySet().stream()
            .map(service ->
                new TracesData.ResourceSpans(
                    Resource.ofService(service.getKey()),
                    "",
                    List.of(new TracesData.ScopeSpans(scope, "", service.getValue()))))
            .toList());
  }

  /// An id must have a bit set, and so must a trace id that ends in one.
  private String spanId() {
    return HexFormat.of().toHexDigits(random.nextLong() | 1);
  }

  private long millis(int from, int to) {
    return random.nextLong(from * MILLI, to * MILLI);
  }
}
