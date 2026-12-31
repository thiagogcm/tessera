package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CrossFilterTest {
  private record Request(String service, String result, int millis) {
    int band() {
      return millis / 100;
    }
  }

  private static final CrossFilter.Facet<Request, String> SERVICE =
      CrossFilter.by(Request::service);
  private static final CrossFilter.Facet<Request, String> RESULT = CrossFilter.by(Request::result);
  private static final CrossFilter.Facet<Request, Integer> BAND = CrossFilter.by(Request::band);

  @Test
  void optionCountsKeepAlternativesAvailableWhenTheCurrentCombinationMatchesNothing() {
    var inventory = new Request("inventory", "timeout", 500);
    var payment = new Request("payment", "timeout", 499);
    var all = List.of(inventory, payment, new Request("payment", "ok", 502), inventory);
    var timeouts = new CrossFilter<Request>().where(RESULT, "timeout").where(BAND, 5);
    var filtered = timeouts.where(SERVICE, "payment");
    assertThat(filtered.matches(all)).isEmpty();
    assertThat(filtered.counts(SERVICE, all)).isEqualTo(Map.of("inventory", 2L));
    assertThat(filtered.counts(RESULT, all)).isEqualTo(Map.of("ok", 1L));
    assertThat(filtered.counts(BAND, all)).isEqualTo(Map.of(4, 1L));
    assertThat(filtered.without(BAND).matches(all)).containsExactly(payment);
    assertThat(filtered.where(SERVICE, "inventory").matches(all))
        .containsExactly(inventory, inventory);
    assertThat(timeouts.matches(all)).containsExactly(inventory, inventory);
  }

  @Test
  void multipleServicesShareOneErrorFilterAndClearingTheLastServiceRestoresAllFailures() {
    var a = new Request("inventory", "timeout", 210);
    var b = new Request("payment", "timeout", 320);
    var c = new Request("shipping", "timeout", 450);
    var rows = List.of(a, b, c, new Request("shipping", "ok", 35));
    var filter =
        new CrossFilter<Request>()
            .where(RESULT, "timeout")
            .toggle(SERVICE, "inventory")
            .toggle(SERVICE, "shipping");
    assertThat(filter.matches(rows)).containsExactly(a, c);
    var shipping = filter.toggle(SERVICE, "inventory");
    assertThat(shipping.matches(rows)).containsExactly(c);
    assertThat(shipping.toggle(SERVICE, "shipping").matches(rows)).containsExactly(a, b, c);
    assertThat(filter.selected(SERVICE, "inventory")).isTrue();
  }

  @Test
  void aReportedZeroSurvivesOnTheCountAxisAndMakesAGapOnTheLatencyAxis() {
    var traffic =
        new TimeSeries<>(
            new TimeWindow(4, 7),
            List.of(
                new Sample<>(4L, List.of(new Request("inventory", "ok", 72))),
                new Sample<>(6L, List.of(new Request("payment", "timeout", 520))),
                new Sample<>(7L, List.of(new Request("payment", "timeout", 730)))));
    var window = traffic.slice(new TimeWindow(4, 6));
    var matches = window.map(new CrossFilter<Request>().where(RESULT, "timeout")::matches);
    assertThat(matches.at(4).orElseThrow().value()).isEmpty();
    assertThat(matches.at(5)).isEmpty();
    var latency = matches.filter(rows -> !rows.isEmpty());
    assertThat(latency.window()).isEqualTo(new TimeWindow(4, 6));
    assertThat(latency.samples()).extracting(Sample::time).containsExactly(6L);
    assertThat(latency.samples().getFirst().value())
        .extracting(Request::millis)
        .containsExactly(520);
  }

  @Test
  void anUndoneChoiceEqualsTheFilterBeforeIt() {
    var timeouts = new CrossFilter<Request>().where(RESULT, "timeout");
    var narrowed = timeouts.toggle(SERVICE, "inventory").toggle(SERVICE, "payment");
    assertThat(narrowed.selectionSize(SERVICE)).isEqualTo(2);
    assertThat(narrowed).isNotEqualTo(timeouts);
    assertThat(narrowed)
        .isEqualTo(timeouts.toggle(SERVICE, "payment").toggle(SERVICE, "inventory"))
        .hasSameHashCodeAs(timeouts.toggle(SERVICE, "payment").toggle(SERVICE, "inventory"));
    var undone = narrowed.toggle(SERVICE, "payment").toggle(SERVICE, "inventory");
    assertThat(undone).isEqualTo(timeouts);
    assertThat(undone.isFiltered()).isTrue();
    assertThat(undone.without(RESULT).isFiltered()).isFalse();
  }
}
