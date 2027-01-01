package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TableLayout;
import java.util.ArrayDeque;
import java.util.List;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class TableColumnsTest {
  private record Check(String name, @Nullable Integer millis) {}

  private static final List<Check> CHECKS =
      List.of(
          new Check("Login", 9),
          new Check("Offline", null),
          new Check("Stock", 100),
          new Check("Order", 9));

  private static final TableColumn<Check, String> NAME =
      TableColumn.of("Service", Check::name).rowHeader().sortable("name", String::compareTo);
  private static final TableColumn<Check, Integer> LATENCY =
      TableColumn.of("Latency", Check::millis)
          .width(CssLength.ch(12))
          .align(TableGrid.Align.NUMERIC)
          .format(ms -> ms + " ms")
          .styles((ms, cell) -> cell.fontWeight(ms > 50 ? 700 : 400))
          .sortable("time", Integer::compare);
  private static final TableColumns<Check> COLUMNS = TableColumns.of(Check::name, NAME, LATENCY);

  @Test
  void ordersRawValuesStablyAndKeepsHeadersAttachedAcrossSorts() {
    var highest =
        renderMain(
            COLUMNS
                .table("checks", "Checks", CHECKS, LATENCY.descending())
                .tableLayout(TableLayout.FIXED));
    var lowest = renderMain(COLUMNS.table("checks", "Checks", CHECKS, LATENCY.ascending()));
    assertThat(highest.elements("tbody th"))
        .extracting(Element::text)
        .containsExactly("Stock", "Login", "Order", "Offline");
    assertThat(lowest.elements("tbody th"))
        .extracting(Element::text)
        .containsExactly("Login", "Order", "Stock", "Offline");
    assertThat(highest.element("tbody tr:last-child td")).hasText("");
    var peak = highest.element("tbody td");
    assertThat(peak).hasText("100 ms");
    assertThat(highest.ruleOf(peak)).contains("font-weight:700");
    assertThat(highest.element("[aria-sort=descending]")).hasAttribute("scope", "col");
    assertThat(peak.previousElementSibling()).hasText("Stock").hasAttribute("scope", "row");
    assertThat(highest.elements("[aria-sort]")).hasSize(1);
    assertThat(highest.elements("thead button, thead a")).isEmpty();
    assertThat(highest.ruleOf(highest.element("col:last-child"))).contains("inline-size:12ch");
  }

  @Test
  void staticHeadersLinkToTheNextOrderAndEmptyResultsKeepTheirControls() {
    var table = COLUMNS.table("checks", "Checks", List.of(), NAME.ascending());
    var links =
        table.sortHeaders((label, next) ->
            Elements.a("/checks/" + next.key() + "/" + (next.descending() ? "down" : "up") + "/")
                .child(label));
    var page = renderMain(links);
    assertThat(page.element("[aria-sort=ascending] a")).hasAttribute("href", "/checks/name/down/");
    assertThat(page.element("th:last-child a")).hasAttribute("href", "/checks/time/up/");
    assertThat(page.elements("tbody tr")).isEmpty();
    assertThat(renderMain(table).elements("a")).isEmpty();
  }

  @Test
  void displaysTheReadingThatDeterminedTheOrder() {
    var backlog = new ArrayDeque<>(List.of(12, 3, 8));
    var queued =
        TableColumn.<String, Integer>of("Queued", _ -> backlog.poll())
            .format(n -> n + " tasks")
            .sortable("queue", Integer::compare);
    var workers = TableColumns.of((String name) -> name, queued);
    var page =
        renderMain(workers.table("workers", "Workers", List.of("a", "b", "c"), queued.ascending()));
    assertThat(page.elements("tbody td"))
        .extracting(Element::text)
        .containsExactly("3 tasks", "8 tasks", "12 tasks");
  }

  @Test
  void refusesAmbiguousOrUnknownOrders() {
    var columns = TableColumns.of(Check::name, NAME, LATENCY, NAME);
    assertThatIllegalArgumentException().isThrownBy(() -> columns.table("a", "Checks", CHECKS));
    var unknown = new TableOrder("region", false);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> COLUMNS.table("b", "Checks", CHECKS, unknown));
  }
}
