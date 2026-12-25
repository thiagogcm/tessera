package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.components.sampling.TailSampler;
import dev.nthings.otlp4j.components.sampling.TraceMatch;
import dev.nthings.otlp4j.components.sampling.TraceRule;
import dev.nthings.otlp4j.model.TracesData;
import java.time.Duration;
import java.util.ArrayList;
import java.util.function.Predicate;

/// What the reader chooses about the sampler of the gateway.
///
/// @param errors whether it keeps every trace with an error
/// @param slow whether it keeps every trace that takes [#SLOW] or longer
/// @param share the percentage it keeps of the other traces
record Settings(boolean errors, boolean slow, int share) {
  static final Settings FIRST = new Settings(true, true, 10);

  static final Duration SLOW = Duration.ofSeconds(1);

  /// How long the sampler waits for more spans after the root of a trace.
  static final Duration WAIT = Duration.ofMillis(1500);

  /// The names of the rules, which the metrics of the sampler carry.
  static final String ERRORS_RULE = "errors";

  static final String SLOW_RULE = "slow";
  static final String PAGE_RULE = "this-page";

  /// Looks at each trace the sampler decides about, before its rules do.
  interface Watch {
    void decides(TracesData trace);
  }

  TailSampler sampler(Watch watch) {
    var rules = new ArrayList<TraceRule>();
    Predicate<TracesData> page = TraceMatch.resourceAttribute("service.name", PageLoad.SERVICE);
    rules.add(
        TraceRule.keep(
            PAGE_RULE,
            trace -> {
              watch.decides(trace);
              return page.test(trace);
            }));
    if (errors) {
      rules.add(TraceRule.keep(ERRORS_RULE, TraceMatch.hasError()));
    }
    if (slow) {
      rules.add(TraceRule.keep(SLOW_RULE, TraceMatch.lastsAtLeast(SLOW)));
    }
    return TailSampler.of(rules.toArray(TraceRule[]::new))
        .withRemainder(share / 100.0)
        .withRootWait(WAIT);
  }

  /// The gateway of [Station#line(Settings)] as its source reads without the probes of the bench.
  String java() {
    var rules = new ArrayList<String>();
    rules.add(
        "TraceRule.keep(\"this-page\",\n"
            + "            TraceMatch.resourceAttribute(\"service.name\", \"your-browser\"))");
    if (errors) {
      rules.add("TraceRule.keep(\"errors\", TraceMatch.hasError())");
    }
    if (slow) {
      rules.add(
          "TraceRule.keep(\"slow\",\n            TraceMatch.lastsAtLeast(Duration.ofSeconds(1)))");
    }
    return """
    var gateway = Gateway.builder();
    var shop = gateway.input(Signal.TRACES);
    var out = gateway.exporter(backend);
    var rates = gateway.connector(
        SpanMetrics.defaults().withInterval(Duration.ofSeconds(1)));

    gateway.traces()
        .from(shop)
        .via(ResourceFilter.drop(
            Match.resourceAttribute("service.name", "synthetic-monitor")))
        .map(traces -> traces.mapSpans(span -> span.mapAttributes(
            attributes -> attributes.replace("enduser.id", "***"))))
        .via(TailSampler.of(
            %s)
            .withRemainder(%s)
            .withRootWait(Duration.ofMillis(1500)))
        .to(out);
    gateway.traces("rates").from(shop).to(rates);
    gateway.metrics().from(rates).to(out);

    gateway.start();\
    """
        .formatted(String.join(",\n        ", rules), share / 100.0);
  }
}
