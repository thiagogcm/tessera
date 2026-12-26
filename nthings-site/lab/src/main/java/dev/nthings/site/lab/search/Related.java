package dev.nthings.site.lab.search;

import dev.nthings.site.lab.search.Terms.Token;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.queries.mlt.MoreLikeThis;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;

/// A section that is about the same things as another page of its documentation.
///
/// @param section where it is
/// @param page the title of the page that has it
/// @param words what both are about, with the most telling word first
public record Related(Entry section, String page, List<String> words) {
  private static final String TEXT = "text";

  /// The most sections for one page, each from a different page.
  private static final int SECTIONS = 3;

  /// The most words that a section shows.
  private static final int WORDS = 3;

  /// How close a section has to come to the best match, which is a section of the page itself.
  private static final float LEAST = 0.35f;

  /// A word in more than one of this many sections says little about any of them.
  private static final int COMMON = 5;

  /// Words that are rare enough to stand out and still say nothing, units, and the parts of the
  /// package names.
  private static final Set<String> EMPTY =
      Terms.OF_SITE
          .of(
              "about all any both dev each else following KiB later long MiB must nthings ok only"
                  + " same still than through up via what when which within you your")
          .stream()
          .map(Token::term)
          .collect(Collectors.toUnmodifiableSet());

  /// The sections that are related to each page, by the address of the page. `entries` has the
  /// pages of one documentation.
  public static Map<String, List<Related>> of(List<Entry> entries) {
    var pages =
        entries.stream()
            .collect(Collectors.groupingBy(Related::page, LinkedHashMap::new, Collectors.toList()));
    try (var directory = new ByteBuffersDirectory()) {
      try (var writer = new IndexWriter(directory, new IndexWriterConfig(Terms.OF_SITE))) {
        for (var entry : entries) {
          var document = new Document();
          document.add(new TextField(TEXT, text(entry), Field.Store.NO));
          writer.addDocument(document);
        }
        // One segment keeps the entries in their order.
        writer.forceMerge(1);
      }
      try (var reader = DirectoryReader.open(directory)) {
        var alike = new MoreLikeThis(reader);
        alike.setAnalyzer(Terms.OF_SITE);
        alike.setFieldNames(new String[] {TEXT});
        alike.setStopWords(EMPTY);
        // The stem of TLS has two letters.
        alike.setMinWordLen(2);
        alike.setMinDocFreq(2);
        alike.setMaxDocFreq(Math.max(2, entries.size() / COMMON));
        alike.setBoost(true);
        var documentation =
            new Documentation(entries, pages, spellings(entries), new IndexSearcher(reader));
        var related = new LinkedHashMap<String, List<Related>>();
        for (var page : pages.entrySet()) {
          var text = page.getValue().stream().map(Related::text).collect(Collectors.joining(" "));
          var query = (BooleanQuery) alike.like(TEXT, new StringReader(text));
          related.put(page.getKey(), documentation.related(page.getKey(), query));
        }
        return related;
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String page(Entry section) {
    return section.url().replaceFirst("#.*", "");
  }

  private static String text(Entry section) {
    return section.title() + ". " + section.text();
  }

  /// The sections of a documentation, by number and by page, and the index of their text.
  private record Documentation(
      List<Entry> sections,
      Map<String, List<Entry>> pages,
      Map<String, String> spellings,
      IndexSearcher searcher) {

    /// The best matches of `query`, which has the words that stand out in `page`.
    List<Related> related(String page, BooleanQuery query) throws IOException {
      var related = new ArrayList<Related>();
      var seen = new HashSet<>(Set.of(page));
      var hits = searcher.search(query, sections.size()).scoreDocs;
      for (var hit : hits) {
        if (related.size() == SECTIONS || hit.score < hits[0].score * LEAST) {
          break;
        }
        var section = sections.get(hit.doc);
        var words = words(query, hit.doc);
        if (!words.isEmpty() && seen.add(page(section))) {
          var title = pages.get(page(section)).getFirst().title();
          related.add(new Related(section, title, words));
        }
      }
      return List.copyOf(related);
    }

    /// The words of `query` that add the most to the score of a section.
    private List<String> words(BooleanQuery query, int section) throws IOException {
      var points = new HashMap<String, Float>();
      for (var clause : query) {
        if (clause.query() instanceof BoostQuery boosted
            && boosted.getQuery() instanceof TermQuery word
            && Character.isLetter(word.getTerm().text().charAt(0))) {
          var adds = searcher.explain(boosted, section).getValue().floatValue();
          if (adds > 0) {
            points.put(word.getTerm().text(), adds);
          }
        }
      }
      return points.entrySet().stream()
          .sorted(
              Map.Entry.<String, Float>comparingByValue(Comparator.reverseOrder())
                  .thenComparing(Map.Entry.comparingByKey()))
          .limit(WORDS)
          .map(word -> spellings.get(word.getKey()))
          .toList();
    }
  }

  /// How `entries` spell each term most often.
  private static Map<String, String> spellings(List<Entry> entries) {
    var forms = new HashMap<String, Map<String, Integer>>();
    for (var entry : entries) {
      var text = text(entry);
      for (var token : Terms.OF_SITE.of(text)) {
        forms
            .computeIfAbsent(token.term(), _ -> new TreeMap<>())
            .merge(text.substring(token.start(), token.end()), 1, Integer::sum);
      }
    }
    var spellings = new HashMap<String, String>();
    forms.forEach((term, counts) ->
        spellings.put(
            term, Collections.max(counts.entrySet(), Map.Entry.comparingByValue()).getKey()));
    return spellings;
  }
}
