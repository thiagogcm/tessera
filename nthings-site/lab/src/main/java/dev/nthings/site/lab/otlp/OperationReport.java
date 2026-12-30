package dev.nthings.site.lab.otlp;

import static dev.nthings.tessera.components.TableGrid.Align.NUMERIC;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.Wiring;
import dev.nthings.site.lab.otlp.Rates.Operation;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveTable;
import dev.nthings.tessera.components.*;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.*;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Counters are cumulative, independent of the displayed slice of the checkout timeline.
final class OperationReport {
  private static final TableColumn<Operation, Long> CALLS =
      TableColumn.of("Calls", Operation::calls)
          .width(pct(14))
          .align(NUMERIC)
          .sortable("calls", Long::compare);
  private TableOrder order = CALLS.descending();
  private List<Operation> snapshot = List.of();
  private @Nullable DataTable table;

  IntoElement show(List<Operation> operations, Wiring wiring) {
    if (operations.isEmpty()) {
      return p("Waiting for the first span metrics.");
    }
    // The bench also repaints for hover, traffic and trace delivery between metric exports.
    if (table == null || !snapshot.equals(operations)) {
      snapshot = operations;
      table = report(operations, order);
    }
    var report = table;
    if (wiring == Wiring.INERT) return report;
    return wiring.enhance(
        div(),
        (_, host) ->
            LiveElement.of(host)
                .child(
                    LiveTable.of(
                        report,
                        next -> {
                          order = next;
                          table = null;
                        })));
  }

  private static DataTable report(List<Operation> operations, TableOrder order) {
    // Keep every operation on the same horizontal bucket scale, even when sorted.
    int first = Integer.MAX_VALUE;
    int last = -1;
    for (var op : operations) {
      for (int i = 0; i < op.buckets().size(); i++) {
        if (op.buckets().get(i) > 0) {
          first = Math.min(first, i);
          last = Math.max(last, i);
        }
      }
    }
    int low = first;
    int high = last;
    var name =
        TableColumn.of("Operation", (Operation op) -> op)
            .rowHeader()
            .width(pct(27))
            .sortable(
                "operation",
                Comparator.comparing(Operation::name).thenComparing(Operation::service))
            .render(op ->
                fragment(
                    strong(op.name()), small(op.service()).block().textColor(Tokens.TEXT_MUTED)));
    var errors =
        TableColumn.of("Errors", Operation::errors)
            .align(NUMERIC)
            .sortable("errors", Long::compare)
            .styles((count, cell) -> {
              if (count > 0) cell.textColor(Tokens.STATUS_DANGER_TEXT).fontWeight(700);
            });
    var duration =
        TableColumn.of("Duration", (Operation op) -> op)
            .width(pct(23))
            .render(op -> histogram(op, low, high));
    var bound =
        TableColumn.of("P95 bound", Operation::within95)
            .align(NUMERIC)
            .width(pct(20))
            .sortable("p95", Double::compare)
            .format(OperationReport::bound);
    return TableColumns.of(Operation::key, name, CALLS, errors, duration, bound)
        .table("operation-metrics", "Server calls before sampling", operations, order)
        .tableLayout(TableLayout.FIXED)
        .stackBelow(rem(33))
        .scopeStyles(s ->
            s.root(root -> root.fontSize(rem(.875)))
                .select(
                    ":scope table :is(thead, tbody) tr :is(th, td)",
                    cell -> cell.px(rem(.375)).py(rem(.625)))
                .select(":scope th button", button -> button.px(rem(.25)))
                .select(":scope summary", sum -> sum.cursor(Cursor.POINTER))
                .select(":scope summary:focus-visible", sum -> sum.focusRing(Look.TRACE)));
  }

  /// A sparkline for scanning and a readable, keyboard-accessible list of the occupied buckets.
  private static IntoElement histogram(Operation op, int first, int last) {
    var max = op.buckets().stream().mapToLong(Long::longValue).max().orElse(0);
    if (max == 0) return text("No calls");
    var bars =
        span()
            .ariaHidden(true)
            .inlineFlex()
            .verticalAlign(VerticalAlign.MIDDLE)
            .itemsEnd()
            .gap(px(2))
            .blockSize(rem(1.75))
            .inlineSize(pct(75));
    var buckets = ul().ps(rem(1)).mt(rem(.5));
    for (int i = first; i <= last; i++) {
      long count = i < op.buckets().size() ? op.buckets().get(i) : 0;
      var bar = span().flexGrow(1).bg(Look.TRACE);
      if (count > 0) {
        var lower = i == 0 ? "" : "over " + bound(op.bounds().get(i - 1));
        var upper =
            i == op.bounds().size() ? "" : (i == 0 ? "up to " : " to ") + bound(op.bounds().get(i));
        var label = lower + upper + " · " + count + (count == 1 ? " call" : " calls");
        var height = Math.max(6, 100.0 * count / max);
        bar.attr("title", label).live(s -> s.blockSize(pct(height)));
        buckets.child(li(label));
      }
      bars.child(bar);
    }
    return details(summary(bars).ariaLabel("Duration buckets for " + op.key()), buckets);
  }

  private static String bound(double seconds) {
    return Double.isInfinite(seconds)
        ? "over 60 s"
        : TraceView.time(Duration.ofNanos(Math.round(seconds * 1e9)));
  }
}
