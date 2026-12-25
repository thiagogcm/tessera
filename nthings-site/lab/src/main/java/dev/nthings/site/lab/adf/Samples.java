package dev.nthings.site.lab.adf;

import static dev.nthings.adf4j.ast.Adf.*;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.PanelType;
import dev.nthings.adf4j.ast.StatusColor;
import dev.nthings.adf4j.ast.TaskState;
import java.time.LocalDate;

/// Documents to open on the bench, made with the library's own builder.
public final class Samples {
  private Samples() {}

  /// A made-up incident review, with the blocks such pages use.
  public static final AdfDocument INCIDENT =
      doc(
          heading(1, "Checkout latency, 14 November"),
          paragraph(
              status("Resolved", StatusColor.GREEN),
              text("  Opened "),
              date(LocalDate.of(2026, 11, 14)),
              text(" by "),
              mention("5b10a2844c20165700ede21g", "@Ana"),
              text(", closed after 47 minutes.")),
          panel(
              PanelType.WARNING,
              paragraph(
                  text("The cache was healthy. "),
                  text("Its connection pool was not.", strong()),
                  text(" Alerts watched the first and missed the second."))),
          heading(2, "What we saw"),
          table(
              tableRow(tableHeader("Signal"), tableHeader("Before"), tableHeader("Peak")),
              tableRow(tableCell("p99 latency"), tableCell("180 ms"), tableCell("4.2 s")),
              tableRow(tableCell("Pool wait"), tableCell("0 ms"), tableCell("3.9 s")),
              tableRow(tableCell("Error rate"), tableCell("0.1 %"), tableCell("6.8 %"))),
          heading(2, "The fix"),
          paragraph(
              text("Cap the wait and fail fast, so "),
              text("checkout", code()),
              text(" can fall back to the database.")),
          codeBlock(
              "java",
              """
              var pool = PoolConfig.builder()
                  .maxTotal(64)
                  .maxWait(Duration.ofMillis(50))
                  .build();\
              """),
          heading(2, "Follow-up"),
          taskList(
              taskItem(TaskState.DONE, "Alert on pool wait, not only on cache hit rate"),
              taskItem(TaskState.TODO, "Load test checkout with the cache unavailable")),
          expand("Why the first alert did not fire", "It averaged over five minutes."));

  public static String json(AdfDocument document) {
    return JsonText.format(AdfJson.write(document)).text();
  }
}
