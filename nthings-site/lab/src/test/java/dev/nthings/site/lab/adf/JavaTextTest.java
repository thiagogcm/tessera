package dev.nthings.site.lab.adf;

import static dev.nthings.adf4j.ast.Adf.*;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.ast.PanelType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Java text")
class JavaTextTest {

  @Test
  @DisplayName("a short node is one call")
  void writesOneLine() {
    assertThat(JavaText.of(paragraph("It averaged over \"five\" minutes.")))
        .isEqualTo("paragraph(\"It averaged over \\\"five\\\" minutes.\")");
  }

  @Test
  @DisplayName("a long node puts one argument on each line")
  void breaksLongCalls() {
    var panel =
        panel(
            PanelType.WARNING,
            paragraph(
                text("The cache was healthy. "), text("Its connection pool was not.", strong())));

    assertThat(JavaText.of(panel))
        .isEqualTo(
            """
            panel(
                PanelType.WARNING,
                paragraph(
                    text("The cache was healthy. "),
                    text("Its connection pool was not.", strong())))\
            """);
  }

  @Test
  @DisplayName("the sample reads as the source that built it")
  void writesTheSample() {
    assertThat(JavaText.of(Samples.INCIDENT))
        .contains(
            "doc(",
            "heading(1, \"Checkout latency, 14 November\")",
            "status(\"Resolved\", StatusColor.GREEN)",
            "date(LocalDate.of(2026, 11, 14))",
            "tableHeader(\"Signal\")");
  }
}
