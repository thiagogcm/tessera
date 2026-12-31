package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.browser.example.ServiceStyle.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.visualization.SeriesView;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The checkouts that match the filters, one page at a time. Opening the list pauses the feed.
final class ServiceCheckouts {
  private static final int PAGE_SIZE = 12;

  private final SeriesView<Report> view;
  private final ServiceFilters filters;
  private final ServiceInspector inspector;
  private boolean expanded;
  private int page;

  /// The matches that `page` counts in. Any other list starts at its first page.
  private @Nullable List<Checkout> paged;

  ServiceCheckouts(SeriesView<Report> view, ServiceFilters filters, ServiceInspector inspector) {
    this.view = view;
    this.filters = filters;
    this.inspector = inspector;
  }

  void collapse() {
    expanded = false;
  }

  private void toggle() {
    expanded = !expanded;
    paged = null;
    if (expanded) {
      view.pause();
    }
  }

  private int page(List<Checkout> rows) {
    return rows == paged ? page : 0;
  }

  private void turn(List<Checkout> rows, int step) {
    page = Math.clamp(page(rows) + step, 0, (rows.size() - 1) / PAGE_SIZE);
    paged = rows;
  }

  TagElement render(Bindings bind) {
    var toggle = control(expanded ? "Hide checkouts" : "View checkouts").ariaExpanded(expanded);
    var header = row().child(bind.button(toggle, this::toggle));
    var panel = div(header).grid().gap(px(8)).minInlineSize(zero());
    if (!expanded) {
      return panel;
    }
    var rows = filters.matches();
    if (rows.isEmpty()) {
      return panel.child(small("No checkouts to display.").textColor(DIM));
    }
    int start = page(rows) * PAGE_SIZE;
    int end = Math.min(start + PAGE_SIZE, rows.size());
    // A native disabled button would drop keyboard focus on the first and last page.
    var previous = control("Previous").ariaDisabled(start == 0);
    var next = control("Next").ariaDisabled(end == rows.size());
    header.child(
        row()
            .child(bind.button(previous, () -> turn(rows, -1)))
            .child(small((start + 1) + "–" + end + " of " + rows.size()).ariaLive(AriaLive.POLITE))
            .child(bind.button(next, () -> turn(rows, 1))));
    var reports = filters.visible().series();
    var body = tbody();
    for (var checkout : rows.subList(start, end)) {
      var report = reports.at(checkout.second()).orElseThrow();
      body.child(
          tr(
                  th(inspector.checkout(bind, report, checkout))
                      .attr("scope", "row")
                      .textAlign(TextAlign.START)
                      .py(px(3)),
                  td(clock(checkout.second())),
                  td(checkout.service()),
                  td(checkout.result()),
                  td(checkout.millis() + " ms"))
              .key(checkout.id()));
    }
    return panel.child(
        div(table(
                    caption("Matching checkouts, newest second first").textAlign(TextAlign.START),
                    thead(
                        tr(
                            heading("Checkout"),
                            heading("Time"),
                            heading("Service"),
                            heading("Result"),
                            heading("Latency"))),
                    body)
                .inlineSize(pct(100))
                .minInlineSize(px(525))
                .textAlign(TextAlign.START)
                .fontSize(px(14)))
            .minInlineSize(zero())
            .overflowX(Overflow.AUTO)
            .tabIndex(0));
  }

  private static TagElement heading(String title) {
    return th(title).attr("scope", "col").textAlign(TextAlign.START).py(px(6));
  }
}
