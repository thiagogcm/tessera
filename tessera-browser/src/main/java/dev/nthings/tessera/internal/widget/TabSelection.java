package dev.nthings.tessera.internal.widget;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Which tab is selected and which one holds the tab stop, decided without the DOM:
/// [TabsController] translates browser events into these transitions and shows the result.
///
/// - `tabs`: the tabs in order.
/// - `selected`: the key of the selected tab, or `null` for none.
/// - `stop`: the key of the tab the Tab key reaches, or `null` for none.
record TabSelection(List<Tab> tabs, @Nullable String selected, @Nullable String stop) {

  /// One tab: its key and whether it can be selected.
  record Tab(String key, boolean enabled) {}

  /// Where a navigation key moves in tab order; `NEXT` and `PREVIOUS` wrap.
  enum Move {
    FIRST,
    LAST,
    NEXT,
    PREVIOUS
  }

  TabSelection {
    tabs = List.copyOf(tabs);
  }

  /// `tabs` with `selected` selected and holding the tab stop.
  static TabSelection of(List<Tab> tabs, @Nullable String selected) {
    return new TabSelection(tabs, selected, selected);
  }

  /// This selection after an edit left `next` tabs: a selected tab that is gone or disabled gives
  /// way to its nearest enabled neighbor.
  TabSelection withTabs(List<Tab> next) {
    return of(next, survivor(next, selected));
  }

  /// The tab stop after `next` replaced this selection while the tab `focused` had focus: that tab,
  /// or its nearest enabled neighbor in `next`.
  TabSelection withFocus(TabSelection next, String focused) {
    return next.withStop(survivor(next.tabs, focused));
  }

  /// Selects `key` and moves the tab stop to it.
  TabSelection select(String key) {
    return new TabSelection(tabs, key, key);
  }

  /// Moves only the tab stop.
  TabSelection withStop(@Nullable String key) {
    return new TabSelection(tabs, selected, key);
  }

  /// The enabled tab `move` reaches from the enabled tab `from`.
  String target(String from, Move move) {
    var enabled = tabs.stream().filter(Tab::enabled).toList();
    var index = indexOf(enabled, from);
    var target =
        switch (move) {
          case FIRST -> 0;
          case LAST -> enabled.size() - 1;
          case NEXT -> Math.floorMod(index + 1, enabled.size());
          case PREVIOUS -> Math.floorMod(index - 1, enabled.size());
        };
    return enabled.get(target).key();
  }

  /// `key` if it is enabled in `next`, or the enabled tab nearest to where it was: the tabs that
  /// followed it come first, then the ones before it.
  private @Nullable String survivor(List<Tab> next, @Nullable String key) {
    var start = indexOf(next, key);
    if (start < 0) {
      start = successor(next, key);
    }
    for (var index = start; index < next.size(); index++) {
      if (next.get(index).enabled()) {
        return next.get(index).key();
      }
    }
    for (var index = start - 1; index >= 0; index--) {
      if (next.get(index).enabled()) {
        return next.get(index).key();
      }
    }
    return null;
  }

  /// The position in `next` of the first tab that followed the removed `key`, or the position `key`
  /// had when none remains.
  private int successor(List<Tab> next, @Nullable String key) {
    var removed = indexOf(tabs, key);
    if (removed < 0) {
      return 0;
    }
    for (var index = removed + 1; index < tabs.size(); index++) {
      var successor = indexOf(next, tabs.get(index).key());
      if (successor >= 0) {
        return successor;
      }
    }
    return Math.min(removed, next.size());
  }

  private static int indexOf(List<Tab> tabs, @Nullable String key) {
    for (var index = 0; index < tabs.size(); index++) {
      if (Objects.equals(tabs.get(index).key(), key)) {
        return index;
      }
    }
    return -1;
  }
}
