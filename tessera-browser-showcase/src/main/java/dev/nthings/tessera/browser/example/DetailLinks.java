package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.LinkedSelection;
import java.util.function.Function;

/// Selects the row whose details the URL fragment names. A plain link to `detail` then works in
/// every view, for Back and Forward and for a shared address.
final class DetailLinks<T> {
  final LinkedSelection<String> selection;
  private final IntervalSeries<T> rows;
  private final Function<T, ElementRef> detail;
  private final String initial;

  /// Selects the row with the key `initial` while the fragment names no row.
  DetailLinks(IntervalSeries<T> rows, Function<T, ElementRef> detail, String initial) {
    this.rows = rows;
    this.detail = detail;
    this.initial = initial;
    selection = new LinkedSelection<>(initial);
  }

  /// A target for every fragment, including those of rows that are off screen.
  Element anchors() {
    return Elements.fragment()
        .children(
            rows.rows().stream()
                .map(row -> Elements.span().id(detail.apply(row.value())))
                .toList());
  }

  /// Start in an effect of the root that places [#anchors()].
  void follow(BrowserRoot root, BrowserServices services) {
    services.onFragmentChange(() -> restore(services));
    restore(services);
    root.invalidate();
  }

  private void restore(BrowserServices services) {
    selection.select(
        rows.rows().stream()
            .filter(row -> services.element(detail.apply(row.value())).fragmentTarget())
            .map(Interval::key)
            .findFirst()
            .orElse(initial));
  }
}
