package dev.nthings.site.lab.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import dev.nthings.site.lab.search.Answer.Match;
import dev.nthings.site.lab.search.Answer.Piece;
import dev.nthings.site.lab.search.Answer.Reason;
import dev.nthings.site.lab.search.Entry.Kind;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("The search index")
class SearchIndexTest {
  private static final Entry SAMPLING =
      new Entry(
          Kind.DOCS,
          "Sampling",
          "/sampling/",
          "Guide",
          "Keep a share of the traces. A sampler decides by the trace id.");
  private static final Entry EXPORTER =
      new Entry(
          Kind.TYPE,
          "SpanExporter",
          "/types/#SpanExporter",
          "org.gate",
          "Sends telemetry to the backend. void export(TracesData traces)");
  private static final Entry POST =
      new Entry(
          Kind.POST,
          "Hello",
          "/hello/",
          "Blog",
          "Don't panic: the exporter waits. " + "So. ".repeat(80) + "Then it retries.");

  private static final SearchIndex INDEX =
      SearchIndex.read(SearchIndex.write(List.of(SAMPLING, EXPORTER, POST)));

  private static List<Entry> find(String query) {
    return INDEX.ask(query).hits().stream().map(Answer.Hit::entry).toList();
  }

  @ParameterizedTest
  @CsvSource({
    "sampled traces, Sampling",
    "keeps, Sampling",
    "span exporter, SpanExporter",
    "SpanExporter, SpanExporter",
    "spanexporter, SpanExporter",
    "spanExp, SpanExporter",
    "telemtry, SpanExporter",
    "how does it retry, Hello",
    "dont, Hello",
  })
  @DisplayName("finds other endings, parts of names, beginnings, mistakes and questions")
  void finds(String query, String title) {
    assertThat(find(query)).first().extracting(Entry::title).isEqualTo(title);
    assertThat(INDEX.ask(query).complete()).isTrue();
  }

  @Test
  @DisplayName("gives back every entry as it was")
  void keepsEntries() {
    assertThat(INDEX.size()).isEqualTo(3);
    assertThat(find("traces exporter")).containsExactly(EXPORTER);
    assertThat(find("panic")).containsExactly(POST);
  }

  @Test
  @DisplayName("looks for close spellings only when the site has nothing that starts like the word")
  void looksForCloseSpellings() {
    var exact = INDEX.ask("trace").stems().getFirst();
    var close = INDEX.ask("tracr").stems().getFirst();

    assertThat(exact.isClose()).isFalse();
    assertThat(exact.matches()).contains(new Match("trace", 1));
    assertThat(close.isClose()).isTrue();
    assertThat(close.matches()).extracting(Match::term).containsExactly("trace");
  }

  @Test
  @DisplayName("falls back to entries with some of the words, and says so")
  void fallsBack() {
    var answer = INDEX.ask("panic traces");

    assertThat(answer.complete()).isFalse();
    assertThat(answer.hits()).hasSize(3);
    assertThat(INDEX.ask("zzz panic").complete()).isFalse();
    assertThat(find("zzz panic")).containsExactly(POST);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  ", "the", "?!", "zzz", "\u4e2d", "a:b* \"(", "\ud83d\ude80"})
  @DisplayName("has no results for nothing, for common words and for what is not there")
  void findsNothing(String query) {
    assertThat(find(query)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"sampled traces", "span exporter", "telemtry traces", "panic zzz trace"})
  @DisplayName("the reasons for a result add up to its score")
  void explainsScores(String query) {
    var answer = INDEX.ask(query);

    assertThat(answer.hits())
        .isNotEmpty()
        .allSatisfy(hit -> {
          var reasons = INDEX.explain(answer, hit).reasons();
          assertThat(reasons.stream().mapToDouble(Reason::points).sum())
              .isCloseTo(hit.score(), within(1e-4));
        });
  }

  @Test
  @DisplayName("marks each word where it is found, and shows the part of the text that has it")
  void marks() {
    var exporter = INDEX.ask("span exporter");
    var retry = INDEX.ask("retry");
    var text = INDEX.explain(retry, retry.hits().getFirst()).text();

    assertThat(INDEX.explain(exporter, exporter.hits().getFirst()).title())
        .containsExactly(new Piece("Span", 0), new Piece("Exporter", 1));
    assertThat(text).contains(new Piece("retries", 0));
    assertThat(text).first().isEqualTo(new Piece("\u2026 ", -1));
    assertThat(text).extracting(Piece::text).noneMatch(piece -> piece.contains("panic"));
  }

  @Test
  @DisplayName("counts how often a word is there and how the entry spells it")
  void countsForms() {
    var answer = INDEX.ask("trace");
    var hit =
        answer.hits().stream()
            .filter(each -> each.entry().equals(SAMPLING))
            .findFirst()
            .orElseThrow();

    assertThat(INDEX.explain(answer, hit).reasons())
        .singleElement()
        .satisfies(reason -> {
          assertThat(reason.isInTitle()).isFalse();
          assertThat(reason.times()).isEqualTo(2);
          assertThat(reason.forms()).containsExactly("traces", "trace");
        });
  }
}
