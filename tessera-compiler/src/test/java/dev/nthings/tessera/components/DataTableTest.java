package dev.nthings.tessera.components;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.components.TableGrid.Merge.BOTH;
import static dev.nthings.tessera.components.TableGrid.Merge.LEFT;
import static dev.nthings.tessera.components.TableGrid.Merge.UP;
import static dev.nthings.tessera.components.TableGrid.body;
import static dev.nthings.tessera.components.TableGrid.columnHeader;
import static dev.nthings.tessera.components.TableGrid.cornerHeader;
import static dev.nthings.tessera.components.TableGrid.data;
import static dev.nthings.tessera.components.TableGrid.empty;
import static dev.nthings.tessera.components.TableGrid.foot;
import static dev.nthings.tessera.components.TableGrid.head;
import static dev.nthings.tessera.components.TableGrid.row;
import static dev.nthings.tessera.components.TableGrid.rowHeader;
import static dev.nthings.tessera.components.TableGrid.sectionHeader;
import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.em;
import static dev.nthings.tessera.core.Elements.text;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TableLayout;
import dev.nthings.tessera.support.RenderedPage;
import java.util.List;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DataTable")
class DataTableTest {
  private static TableGrid sales;
  private static RenderedPage page;

  @BeforeAll
  static void renderTables() {
    sales =
        TableGrid.of(
            head(
                row(cornerHeader("Area"), LEFT, columnHeader("2026"), LEFT),
                row(UP, BOTH, columnHeader("Q1"), columnHeader("Q2"))),
            body(
                row(sectionHeader("Americas"), LEFT, LEFT, LEFT),
                row(rowHeader("US"), rowHeader("East"), data("12").withAlign(NUMERIC), data("15")),
                row(UP, rowHeader("West"), empty(), data("9"))),
            body(
                row(sectionHeader("Europe"), LEFT, LEFT, LEFT),
                row(rowHeader("DE"), rowHeader("Central"), data("8"), data("11"))),
            foot(row(rowHeader("Total"), LEFT, data("20"), data("35"))));
    page =
        renderMain(
            DataTable.of("Sales", sales).scopeId("sales"),
            DataTable.of("Sales copy", sales).scopeId("copy"));
  }

  private static Element firstTable() {
    return page.element("table");
  }

  private static Element cell(String text) {
    return firstTable().select("th, td").stream()
        .filter(cell -> cell.text().equals(text))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No cell " + text));
  }

  private static List<String> headerTexts(Element cell) {
    return page.referenced(cell, "headers").stream().map(Element::text).toList();
  }

  @Test
  @DisplayName("a focusable region named by the caption holds merged cells and every row group")
  void emitsSpansAndGroups() {
    var region = page.element("[role=region]");
    assertThat(region).hasAttribute("tabindex", "0");
    assertThat(page.target(region, "aria-labelledby")).hasTagName("caption").hasText("Sales");

    var table = firstTable();
    assertThat(cell("Area")).hasAttribute("rowspan", "2").hasAttribute("colspan", "2");
    assertThat(cell("2026")).hasAttribute("colspan", "2");
    assertThat(cell("US")).hasAttribute("rowspan", "2");
    assertThat(table.select("tbody")).hasSize(2);
    assertThat(table.select("tbody td:empty")).hasSize(1);
    assertThat(table.selectFirst("tfoot th")).hasAttribute("colspan", "2").hasText("Total");
  }

  @Test
  @DisplayName("rich captions can read the same while plain captions keep the regions apart")
  void richCaptions() {
    var grid =
        TableGrid.of(
            body(
                row(sectionHeader(a("https://example.com").text("Trial")), LEFT),
                row(cornerHeader(code().text("n")), data("12"))));
    var page =
        renderMain(
            DataTable.of("Results, 2025", grid).caption(text("Results ("), em("TWh"), text(")")),
            DataTable.of("Results, 2026", grid).caption(text("Results ("), em("TWh"), text(")")));

    assertThat(page.elements("[role=region]").eachAttr("aria-label"))
        .containsExactly("Results, 2025", "Results, 2026");
    assertThat(page.elements("caption").eachText()).containsOnly("Results (TWh)");
    assertThat(page.element("caption em")).hasText("TWh");
    assertThat(page.element("th[scope=rowgroup] > a")).hasText("Trial");
    assertThat(page.element("th > code")).hasText("n");
  }

  @Test
  @DisplayName("a table without a caption is rejected, and a hidden caption still names it")
  void captionIsRequired() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> DataTable.of(" ", sales))
        .withMessageContaining("hideCaption()");

    var page = renderMain(DataTable.of("Sales", sales).hideCaption());
    assertThat(page.target(page.element("[role=region]"), "aria-labelledby"))
        .hasTagName("caption")
        .hasText("Sales");
  }

  @Test
  @DisplayName("each cell names its column, section and row headers without leaking across bodies")
  void associatesHeaders() {
    assertThat(headerTexts(cell("US"))).containsExactly("Americas");
    assertThat(headerTexts(cell("12"))).containsExactly("2026", "Q1", "Americas", "US", "East");
    assertThat(headerTexts(cell("9"))).containsExactly("2026", "Q2", "Americas", "US", "West");
    assertThat(headerTexts(firstTable().selectFirst("tbody td:empty")))
        .containsExactly("2026", "Q1", "Americas", "US", "West");
    assertThat(headerTexts(cell("8"))).containsExactly("2026", "Q1", "Europe", "DE", "Central");
    assertThat(headerTexts(cell("20"))).containsExactly("2026", "Q1", "Total");
  }

  @Test
  @DisplayName("a flat table names its cells by header scope alone, unless it stacks into cards")
  void flatTablesUseScopes() {
    var grid =
        TableGrid.of(
            head(row(columnHeader("Region"), columnHeader("Sales"))),
            body(row(rowHeader("East"), data("12"))));

    var flat = renderMain(DataTable.of("Sales", grid));
    assertThat(flat.elements("thead th[scope=col]")).hasSize(2);
    assertThat(flat.elements("tbody th[scope=row]")).hasSize(1);
    assertThat(flat.elements("table [headers], th[id]")).isEmpty();

    var cards = renderMain(DataTable.of("Sales", grid).stackBelow(CssLength.rem(30)));
    assertThat(cards.referenced(cards.element("tbody td"), "headers"))
        .extracting(Element::text)
        .containsExactly("Sales", "East");
  }

  @Test
  @DisplayName("logical widths span two header rows and a total is styled on its cell")
  void sizesLogicalColumnsAndStylesCells() {
    var grid =
        TableGrid.of(
            head(
                row(columnHeader("Region"), columnHeader("Sales"), LEFT),
                row(UP, columnHeader("Q1"), columnHeader("Q2"))),
            body(row(rowHeader("East"), data("12"), data("15"))),
            foot(
                row(
                    rowHeader("Total"),
                    LEFT,
                    data("27").withStyles(s -> s.fontWeight(700)).withAlign(NUMERIC))));
    var table =
        DataTable.of("Sales", grid)
            .columnWidths(CssLength.pct(40), CssLength.auto(), CssLength.px(80))
            .tableLayout(TableLayout.FIXED);
    var rendered = renderMain(table);
    var columns = rendered.elements("table > caption + colgroup > col");
    assertThat(columns).hasSize(3);
    assertThat(rendered.ruleOf(columns.getFirst())).contains("inline-size:40%");
    assertThat(rendered.ruleOf(columns.getLast())).contains("inline-size:80px");
    var total = rendered.element("tfoot td");
    assertThat(total).hasText("27");
    assertThat(rendered.ruleOf(total)).contains("font-weight:700");
    assertThatIllegalArgumentException().isThrownBy(() -> table.columnWidths(CssLength.px(10)));
  }

  @Test
  @DisplayName("keeps rich and nested content in a headerless grid")
  void preservesRichAndNestedContent() {
    var nested = DataTable.of("Nested", TableGrid.of(body(row(data("Inner")))));
    var rich =
        renderMain(
            DataTable.of(
                "Reference",
                TableGrid.of(
                    body(
                        row(
                            data(a("https://example.com").text("Docs")),
                            data(code().text("a < b"))),
                        row(empty(), data(nested))))));

    var table = rich.element("table");
    assertThat(table.selectFirst("td > a"))
        .hasAttribute("href", "https://example.com")
        .hasText("Docs");
    assertThat(table.selectFirst("code")).hasText("a < b");
    assertThat(table.select("thead")).isEmpty();
    assertThat(table.selectFirst("td table caption")).hasText("Nested");
  }

  @Test
  @DisplayName("stacked cards label data cells with their column heading as hidden text")
  void rendersCardLabelsAsContent() {
    var flat =
        TableGrid.of(
            head(
                row(
                    columnHeader("Service"),
                    columnHeader("Region \"AZ\" <zone>", code().text("Region \"AZ\" <zone>")))),
            body(row(rowHeader("gateway"), data("us-east-1"))));
    var cards = renderMain(DataTable.of("Telemetry", flat).stackBelow(CssLength.rem(36)));

    assertThat(cards.element("thead code")).hasText("Region \"AZ\" <zone>");
    assertThat(cards.element("tbody td [aria-hidden=true]")).hasText("Region \"AZ\" <zone>:");
    assertThat(cards.element("tbody td")).hasText("Region \"AZ\" <zone>: us-east-1");
    assertThat(cards.elements("tbody th [aria-hidden=true], zone")).isEmpty();
  }

  @Test
  @DisplayName("cards join the labels of stacked heads and of columns that a cell spans")
  void labelsCardsOfGroupedHeads() {
    var grouped =
        TableGrid.of(
            head(
                row(cornerHeader("Region"), columnHeader("2026"), LEFT, columnHeader("Notes")),
                row(UP, columnHeader("Q1"), columnHeader("Q2"), UP)),
            body(
                row(sectionHeader("Americas"), LEFT, LEFT, LEFT),
                row(rowHeader("East"), data("12"), data("15"), data("Open")),
                row(rowHeader("West"), data("No sales"), LEFT, empty())),
            foot(row(rowHeader("Total"), data("12"), data("15"), empty())));
    var cards = renderMain(DataTable.of("Sales", grouped).stackBelow(CssLength.rem(36)));

    assertThat(cards.elements("tbody td").eachText())
        .containsExactly(
            "2026, Q1: 12", "2026, Q2: 15", "Notes: Open", "2026, Q1, Q2: No sales", "Notes:");
    assertThat(cards.elements("tfoot td").eachText())
        .containsExactly("2026, Q1: 12", "2026, Q2: 15", "Notes:");
  }

  @Test
  @DisplayName("a grid does not stack when a cell spans body rows or a body has its own headers")
  void rejectsStackingSharedCells() {
    var ownHeaders =
        TableGrid.of(
            head(row(columnHeader("Region"), columnHeader("Sales"))),
            body(row(columnHeader("Area"), columnHeader("Total")), row(data("East"), data("12"))));
    for (var grid : List.of(sales, ownHeaders, TableGrid.of(body(row(data("12")))))) {
      assertThatIllegalArgumentException()
          .isThrownBy(() -> DataTable.of("Sales", grid).stackBelow(CssLength.rem(36)));
    }
  }
}
