package dev.nthings.site.lab.search;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.site.lab.search.Entry.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Related sections")
class RelatedTest {
  private static final Entry QUEUES =
      entry(
          "Queues",
          "/docs/queues/",
          "You choose a queue. You retry when TLS fails, and you retry after a timeout.");
  private static final Entry LIMITS =
      entry("Limits", "/docs/queues/#limits", "TLS costs memory. The timeout is long.");
  private static final Entry TRANSPORT =
      entry("Transport", "/docs/transport/", "You pick a protocol.");
  private static final Entry CERTIFICATES =
      entry("Certificates", "/docs/transport/#certificates", "TLS needs them. A retry needs none.");
  private static final Entry HANDSHAKE =
      entry("Handshake", "/docs/transport/#handshake", "TLS retries it once, with a timeout.");
  private static final Entry LOGS =
      entry("Logs", "/docs/logs/", "You read a line. You read one more line.");

  /// Sections about something else, among which the words of the others stand out.
  private static final List<Entry> OTHERS =
      IntStream.range(0, 20)
          .mapToObj(i -> entry("Note " + i, "/docs/notes/#note-" + i, "Number " + i + "."))
          .toList();

  private static Entry entry(String title, String url, String text) {
    return new Entry(Kind.DOCS, title, url, "Docs", text);
  }

  private static List<Related> of(Entry page) {
    var entries =
        new ArrayList<>(List.of(QUEUES, LIMITS, TRANSPORT, CERTIFICATES, HANDSHAKE, LOGS));
    entries.addAll(OTHERS);
    return Related.of(entries).getOrDefault(page.url(), List.of());
  }

  @Test
  @DisplayName("lead to the closest section of another page, with the words both are about")
  void findsTheClosestSection() {
    assertThat(of(QUEUES))
        .singleElement()
        .satisfies(related -> {
          assertThat(related.section()).isEqualTo(HANDSHAKE);
          assertThat(related.page()).isEqualTo("Transport");
          assertThat(related.words()).containsExactlyInAnyOrder("TLS", "retry", "timeout");
        });
  }

  @Test
  @DisplayName("are missing where a page shares only words that say nothing")
  void needsWordsThatStandOut() {
    assertThat(of(LOGS)).isEmpty();
  }

  @Test
  @DisplayName("are missing in a documentation of one page")
  void needsAnotherPage() {
    assertThat(Related.of(List.of(QUEUES, LIMITS))).containsEntry(QUEUES.url(), List.of());
    assertThat(Related.of(List.of())).isEmpty();
  }
}
