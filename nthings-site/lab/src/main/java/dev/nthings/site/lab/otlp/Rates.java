package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Attributes;
import dev.nthings.otlp4j.model.Metric;
import dev.nthings.otlp4j.model.MetricsData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/// The rate, errors and duration of what the services answer, as the backend adds them up from the
/// metrics it receives.
final class Rates {

  /// One operation of one service.
  ///
  /// @param buckets how many calls took up to each of `bounds`, in seconds, and longer than the
  ///   last
  record Operation(
      String service,
      String name,
      long calls,
      long errors,
      List<Long> buckets,
      List<Double> bounds) {

    String key() {
      return service + " " + name;
    }

    private Operation plus(long errors, List<Long> added, List<Double> bounds) {
      var sums = new ArrayList<Long>();
      for (var i = 0; i < added.size(); i++) {
        sums.add(added.get(i) + (i < buckets.size() ? buckets.get(i) : 0));
      }
      var count = added.stream().mapToLong(Long::longValue).sum();
      return new Operation(
          service, name, calls + count, this.errors + errors, List.copyOf(sums), bounds);
    }

    /// The lowest bound that 95 % of the calls are within, or infinity.
    double within95() {
      var wanted = Math.ceil(calls * 0.95);
      long seen = 0;
      for (var i = 0; i < bounds.size(); i++) {
        seen += buckets.get(i);
        if (seen >= wanted) {
          return bounds.get(i);
        }
      }
      return Double.POSITIVE_INFINITY;
    }
  }

  private final Map<String, Operation> operations = new TreeMap<>();

  void add(MetricsData metrics) {
    for (var metric : metrics.metrics()) {
      if (metric.data() instanceof Metric.Histogram(var points, _)) {
        for (var point : points) {
          add(point.attributes(), point.bucketCounts(), point.explicitBounds());
        }
      }
    }
  }

  private void add(Attributes series, List<Long> buckets, List<Double> bounds) {
    var service = series.getString("service.name");
    var name = series.getString("span.name");
    if (service == null
        || name == null
        || !"SPAN_KIND_SERVER".equals(series.getString("span.kind"))) {
      return;
    }
    var failed = "STATUS_CODE_ERROR".equals(series.getString("status.code"));
    var count = buckets.stream().mapToLong(Long::longValue).sum();
    var key = service + " " + name;
    var before =
        operations.getOrDefault(key, new Operation(service, name, 0, 0, List.of(), bounds));
    operations.put(key, before.plus(failed ? count : 0, buckets, bounds));
  }

  List<Operation> operations() {
    return List.copyOf(operations.values());
  }
}
