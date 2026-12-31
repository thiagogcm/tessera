package dev.nthings.tessera.internal.widget;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.internal.widget.TabSelection.Move;
import dev.nthings.tessera.internal.widget.TabSelection.Tab;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Tab selection")
class TabSelectionTest {

  /// Tabs named by `keys`; a leading `!` disables one.
  private static List<Tab> tabs(String keys) {
    return Stream.of(keys.split(" "))
        .filter(key -> !key.isEmpty())
        .map(key -> new Tab(key.replace("!", ""), !key.startsWith("!")))
        .toList();
  }

  @ParameterizedTest
  @CsvSource({
    "b, a b c, b",
    "b, a !b c, c",
    "b, a c d, c",
    "c, a b, b",
    "c, d a !b, a",
    "b, !a !b, ",
    "b, '', "
  })
  @DisplayName("a removed or disabled selection gives way to the nearest enabled tab")
  void selectionSurvivesEdits(String selected, String next, @Nullable String expected) {
    var edited = TabSelection.of(tabs("a b c"), selected).withTabs(tabs(next));

    assertThat(edited.selected()).isEqualTo(expected);
    assertThat(edited.stop()).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({
    "a, NEXT, c",
    "d, NEXT, a",
    "a, PREVIOUS, d",
    "d, PREVIOUS, c",
    "c, FIRST, a",
    "c, LAST, d"
  })
  @DisplayName("navigation skips disabled tabs and wraps at both ends")
  void navigationSkipsDisabledTabs(String from, Move move, String expected) {
    assertThat(TabSelection.of(tabs("a !b c d"), "a").target(from, move)).isEqualTo(expected);
  }

  @Test
  @DisplayName("focus keeps the tab stop on the focused tab without selecting it")
  void focusKeepsTheTabStop() {
    var before = TabSelection.of(tabs("a b c"), "a").withStop("b");

    var kept = before.withFocus(before.withTabs(tabs("a b")), "b");
    assertThat(kept.selected()).isEqualTo("a");
    assertThat(kept.stop()).isEqualTo("b");
    assertThat(before.withFocus(before.withTabs(tabs("a c")), "b").stop()).isEqualTo("c");
    assertThat(kept.select("b").selected()).isEqualTo("b");
  }
}
