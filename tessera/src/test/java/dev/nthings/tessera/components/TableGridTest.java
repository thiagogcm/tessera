package dev.nthings.tessera.components;

import static dev.nthings.tessera.components.TableGrid.Merge.BOTH;
import static dev.nthings.tessera.components.TableGrid.Merge.LEFT;
import static dev.nthings.tessera.components.TableGrid.Merge.UP;
import static dev.nthings.tessera.components.TableGrid.body;
import static dev.nthings.tessera.components.TableGrid.columnHeader;
import static dev.nthings.tessera.components.TableGrid.cornerHeader;
import static dev.nthings.tessera.components.TableGrid.data;
import static dev.nthings.tessera.components.TableGrid.foot;
import static dev.nthings.tessera.components.TableGrid.head;
import static dev.nthings.tessera.components.TableGrid.row;
import static dev.nthings.tessera.components.TableGrid.rowHeader;
import static dev.nthings.tessera.components.TableGrid.sectionHeader;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.components.TableGrid.Anchor;
import dev.nthings.tessera.components.TableGrid.Cell;
import dev.nthings.tessera.components.TableGrid.Entry;
import dev.nthings.tessera.components.TableGrid.Kind;
import dev.nthings.tessera.components.TableGrid.Section;
import dev.nthings.tessera.components.TableGrid.SectionKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("TableGrid")
class TableGridTest {

  @ParameterizedTest
  @MethodSource("invalidGrids")
  @DisplayName("rejects malformed topology at construction")
  void rejectsMalformedTopology(TableGrid.Section[] sections) {
    assertThatIllegalArgumentException().isThrownBy(() -> TableGrid.of(sections));
  }

  @RepeatedTest(200)
  @DisplayName("any division into rectangles resolves to those cells, each under its headers")
  void resolvesAnyDivision(RepetitionInfo run) {
    var random = new Random(run.getCurrentRepetition());
    var columns = 1 + random.nextInt(5);
    var kinds = new ArrayList<SectionKind>();
    if (random.nextBoolean()) {
      kinds.add(SectionKind.HEAD);
    }
    for (var i = 0; i <= random.nextInt(3); i++) {
      kinds.add(SectionKind.BODY);
    }
    if (random.nextBoolean()) {
      kinds.add(SectionKind.FOOT);
    }
    var expected = new ArrayList<Anchor>();
    var sections = new ArrayList<Section>();
    var firstRow = 0;
    for (var kind : kinds) {
      var entries = new Entry[1 + random.nextInt(4)][columns];
      for (var r = 0; r < entries.length; r++) {
        for (var c = 0; c < columns; c++) {
          if (entries[r][c] == null) {
            var cell = randomCell(random, kind, expected.size());
            var height = 1 + random.nextInt(entries.length - r);
            var width = fill(entries, cell, r, c, height, 1 + random.nextInt(columns - c));
            expected.add(new Anchor(cell, firstRow + r, c, height, width, sections.size()));
          }
        }
      }
      sections.add(new Section(kind, Arrays.stream(entries).map(TableGrid::row).toList()));
      firstRow += entries.length;
    }

    var grid = TableGrid.of(sections.toArray(Section[]::new));

    var cells =
        grid.groups().stream()
            .flatMap(group -> group.rows().stream())
            .flatMap(row -> row.cells().stream())
            .toList();
    assertThat(cells).containsExactlyElementsOf(expected);
    for (var cell : cells) {
      assertThat(grid.headers(cell))
          .containsExactlyElementsOf(
              expected.stream()
                  .filter(header -> labels(header, cell, kinds.getFirst() == SectionKind.HEAD))
                  .toList());
    }
  }

  private static Cell randomCell(Random random, SectionKind section, int number) {
    var text = "cell " + number;
    return switch (random.nextInt(section == SectionKind.BODY ? 5 : 4)) {
      case 0 -> columnHeader(text);
      case 1 -> rowHeader(text);
      case 2 -> cornerHeader(text);
      case 3 -> data(text);
      default -> sectionHeader(text);
    };
  }

  /// Places `cell` with its merges at row `r` and column `c`, as wide as the free slots allow, and
  /// returns its width.
  private static int fill(Entry[][] entries, Cell cell, int r, int c, int height, int width) {
    var end = c + 1;
    while (end < c + width && entries[r][end] == null) {
      end++;
    }
    for (var i = r; i < r + height; i++) {
      for (var j = c; j < end; j++) {
        entries[i][j] = i == r ? (j == c ? cell : LEFT) : j == c ? UP : BOTH;
      }
    }
    return end - c;
  }

  private static boolean labels(Anchor header, Anchor cell, boolean leadingHead) {
    var sameGroup = header.group() == cell.group();
    return switch (header.cell().kind()) {
      case COLUMN_HEADER ->
          (sameGroup || (leadingHead && header.group() == 0))
              && header.row() + header.rowSpan() <= cell.row()
              && header.column() < cell.column() + cell.columnSpan()
              && cell.column() < header.column() + header.columnSpan();
      case ROW_HEADER ->
          header.column() + header.columnSpan() <= cell.column()
              && header.row() < cell.row() + cell.rowSpan()
              && cell.row() < header.row() + header.rowSpan();
      case SECTION_HEADER ->
          sameGroup && (cell.cell().kind() == Kind.DATA || cell.cell().kind() == Kind.ROW_HEADER);
      case DATA, CORNER_HEADER -> false;
    };
  }

  private static Arguments invalid(String scenario, TableGrid.Section... sections) {
    return argumentSet(scenario, (Object) sections);
  }

  static Stream<Arguments> invalidGrids() {
    return Stream.of(
        invalid("ragged row", body(row(data("a"), data("b")), row(data("c")))),
        invalid("merge left at the left edge", body(row(LEFT, data("a")))),
        invalid("merge up at the top edge", body(row(UP))),
        invalid(
            "merge both across unrelated cells", body(row(data("a"), data("b")), row(UP, BOTH))),
        invalid("L-shaped cell", body(row(data("a"), LEFT), row(UP, data("hole")))),
        invalid("wrong horizontal continuation", body(row(data("a"), LEFT), row(UP, LEFT))),
        invalid("wrong vertical continuation", body(row(data("a"), LEFT), row(UP, UP))),
        invalid("continuation across groups", head(row(data("a"))), body(row(UP))),
        invalid("no groups"),
        invalid("group without rows", body()),
        invalid("row without cells", body(row())),
        invalid("section header in the head", head(row(sectionHeader("a")))),
        invalid("head after body", body(row(data("a"))), head(row(data("b")))),
        invalid("two footers", foot(row(data("a"))), foot(row(data("b")))));
  }
}
