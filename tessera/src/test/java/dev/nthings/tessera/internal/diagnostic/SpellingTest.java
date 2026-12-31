package dev.nthings.tessera.internal.diagnostic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Spelling")
class SpellingTest {
  @Test
  @DisplayName("suggests a name at one edit, or one that differs only in case")
  void suggestsNamesAtOneEdit() {
    var random = new Random(1);
    for (var i = 0; i < 20_000; i++) {
      var missing = name(random);
      var candidate = name(random);

      assertThat(Spelling.hint("route", missing, Set.of(candidate)))
          .as("%s for %s", candidate, missing)
          .isEqualTo(
              edits(missing, candidate) == 1 || differsInCase(missing, candidate)
                  ? " Did you mean the route '" + candidate + "'?"
                  : "");
    }
  }

  @Test
  @DisplayName("suggests nothing when two names are equally close")
  void leavesTiesOpen() {
    assertThat(Spelling.hint("route", "/gide/", Set.of("/guide/", "/about/")))
        .contains("'/guide/'");
    assertThat(Spelling.hint("route", "/gide/", Set.of("/guide/", "/ride/"))).isEmpty();
  }

  private static String name(Random random) {
    var text = new StringBuilder();
    for (var length = 3 + random.nextInt(3); length > 0; length--) {
      text.append("abA".charAt(random.nextInt(3)));
    }
    return text.toString();
  }

  private static boolean differsInCase(String left, String right) {
    return !left.equals(right) && left.equalsIgnoreCase(right);
  }

  /// The insertions, deletions, substitutions and swaps of neighbors between two names.
  private static int edits(String left, String right) {
    var cost = new int[left.length() + 1][right.length() + 1];
    for (var i = 0; i <= left.length(); i++) {
      for (var j = 0; j <= right.length(); j++) {
        if (i == 0 || j == 0) {
          cost[i][j] = i + j;
          continue;
        }
        var same = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
        cost[i][j] =
            Math.min(cost[i - 1][j - 1] + same, 1 + Math.min(cost[i - 1][j], cost[i][j - 1]));
        if (i > 1
            && j > 1
            && left.charAt(i - 1) == right.charAt(j - 2)
            && left.charAt(i - 2) == right.charAt(j - 1)) {
          cost[i][j] = Math.min(cost[i][j], cost[i - 2][j - 2] + 1);
        }
      }
    }
    return cost[left.length()][right.length()];
  }
}
