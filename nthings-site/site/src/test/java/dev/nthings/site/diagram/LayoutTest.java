package dev.nthings.site.diagram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Diagram layout")
class LayoutTest {
  private static final String GRAPH =
      """
      flowchart TB
          app[Application] --> transport
          app --> service
          transport --> codec
          transport -.->|optional| core
          codec --> core
          service --> core
      """;

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  @DisplayName("boxes never overlap and every wire runs along the grid from box to box")
  void drawsCleanWires(boolean horizontal) {
    var layout = Layout.of(Mermaid.graph(GRAPH), horizontal);
    var boxes = List.copyOf(layout.nodes().values());

    assertThat(boxes).hasSize(5);
    assertThat(layout.wires()).hasSize(6);
    for (var i = 0; i < boxes.size(); i++) {
      for (var j = i + 1; j < boxes.size(); j++) {
        assertThat(overlap(boxes.get(i), boxes.get(j))).isFalse();
      }
    }
    for (var wire : layout.wires()) {
      for (var i = 1; i < wire.route().size(); i++) {
        var from = wire.route().get(i - 1);
        var to = wire.route().get(i);
        assertThat(Math.min(Math.abs(from.x() - to.x()), Math.abs(from.y() - to.y())))
            .as("%s to %s", from, to)
            .isLessThan(0.01);
      }
    }
  }

  private static boolean overlap(Layout.Box a, Layout.Box b) {
    return a.x() < b.x() + b.width()
        && b.x() < a.x() + a.width()
        && a.y() < b.y() + b.height()
        && b.y() < a.y() + a.height();
  }

  @Test
  @DisplayName("a line the reader does not know fails with its text")
  void refusesUnknownSyntax() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Mermaid.graph("flowchart TB\n  click app call open()\n"))
        .withMessageContaining("click app call open()");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Mermaid.graph("pie title Pets\n"))
        .withMessageContaining("pie");
  }

  @Test
  @DisplayName("a sequence keeps the order of its messages and blocks")
  void readsSequences() {
    var sequence =
        Mermaid.sequence(
            """
            sequenceDiagram
                participant S as Sender
                participant Q as Queue
                S->>Q: Export
                loop Until settled
                    Q-->>S: Retry
                end
                opt Sender closes
                    S->>Q: Flush
                end
            """);

    assertThat(sequence.participants()).containsExactly("Sender", "Queue");
    assertThat(sequence.steps())
        .containsExactly(
            new Mermaid.Step.Message(0, 1, "Export", false),
            new Mermaid.Step.Block(Mermaid.BlockKind.LOOP, "Until settled"),
            new Mermaid.Step.Message(1, 0, "Retry", true),
            new Mermaid.Step.BlockEnd(),
            new Mermaid.Step.Block(Mermaid.BlockKind.OPTIONAL, "Sender closes"),
            new Mermaid.Step.Message(0, 1, "Flush", false),
            new Mermaid.Step.BlockEnd());
  }
}
