package dev.nthings.site.lab.search;

import dev.nthings.site.lab.search.Answer.Finding;
import dev.nthings.site.lab.search.Answer.Hit;
import dev.nthings.site.lab.search.Answer.Match;
import dev.nthings.site.lab.search.Answer.Piece;
import dev.nthings.site.lab.search.Answer.Reason;
import dev.nthings.site.lab.search.Answer.Stem;
import dev.nthings.site.lab.search.Answer.Word;
import dev.nthings.site.lab.search.Terms.Token;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.LeafReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.index.TermsEnum;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.DisjunctionMaxQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopScoreDocCollectorManager;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.automaton.CompiledAutomaton;
import org.apache.lucene.util.automaton.LevenshteinAutomata;
import org.jspecify.annotations.Nullable;

/// The entries of the site in a Lucene index. The build writes it, and the page reads it.
///
/// The score of a result is a plain sum, so that it can be shown: for every stem of the query, what
/// its best match in the title adds, and what its best match in the text adds.
public final class SearchIndex {
  private static final String KIND = "kind";
  private static final String TITLE = "title";
  private static final String URL = "url";
  private static final String PLACE = "place";
  private static final String TEXT = "text";

  /// How much more a match in a title counts than one in a text.
  private static final float IN_TITLE = 3;

  private static final float SAME = 1;
  private static final float LONGER = 0.4f;
  private static final float CLOSE = 0.5f;

  /// A shorter stem has to be there as it is, and one from [#LONG] letters on may have two
  /// mistakes.
  private static final int SHORT = 3;

  private static final int LONG = 7;

  /// The most terms of the index that stand in for one stem.
  private static final int MATCHES = 40;

  /// How much of a text a result shows, and how much of that comes before the first match.
  private static final int EXCERPT = 230;

  private static final int LEAD = 50;

  private final LeafReader terms;
  private final IndexSearcher searcher;
  private final List<Entry> entries;

  private SearchIndex(LeafReader terms, List<Entry> entries) {
    this.terms = terms;
    this.searcher = new IndexSearcher(terms);
    this.entries = entries;
  }

  // --- The file -----------------------------------------------------------------------------

  /// An index of `entries`, as text that [#read(String)] takes back.
  public static String write(List<Entry> entries) {
    var settings = new IndexWriterConfig(Terms.OF_SITE).setUseCompoundFile(false);
    settings.getMergePolicy().setNoCFSRatio(0);
    try (var directory = new ByteBuffersDirectory()) {
      try (var writer = new IndexWriter(directory, settings)) {
        for (var entry : entries) {
          var document = new Document();
          document.add(new StoredField(KIND, entry.kind().name()));
          document.add(new TextField(TITLE, entry.title(), Field.Store.YES));
          document.add(new StoredField(URL, entry.url()));
          document.add(new StoredField(PLACE, entry.place()));
          document.add(new TextField(TEXT, entry.text(), Field.Store.YES));
          writer.addDocument(document);
        }
        writer.forceMerge(1);
      }
      return Base64.getEncoder().encodeToString(Archive.of(directory));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public static SearchIndex read(String file) {
    try {
      var leaves = DirectoryReader.open(new Archive(Base64.getDecoder().decode(file))).leaves();
      if (leaves.isEmpty()) {
        throw new IllegalArgumentException("The index is empty");
      }
      var leaf = leaves.getFirst().reader();
      var stored = leaf.storedFields();
      var entries = new ArrayList<Entry>();
      for (var i = 0; i < leaf.maxDoc(); i++) {
        var document = stored.document(i);
        entries.add(
            new Entry(
                Entry.Kind.valueOf(document.get(KIND)),
                document.get(TITLE),
                document.get(URL),
                document.get(PLACE),
                document.get(TEXT)));
      }
      return new SearchIndex(leaf, List.copyOf(entries));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  int size() {
    return entries.size();
  }

  // --- Asking -------------------------------------------------------------------------------

  /// Finds the entries with every word of `text`, or with some of them when there is none.
  Answer ask(String text) {
    var words =
        Arrays.stream(text.strip().split("\\s+"))
            .filter(typed -> !typed.isEmpty())
            .map(typed ->
                new Word(
                    typed,
                    Terms.OF_QUERY.of(typed).stream()
                        .map(Token::term)
                        .distinct()
                        .map(this::stem)
                        .toList()))
            .toList();
    var stems = words.stream().flatMap(word -> word.stems().stream()).distinct().toList();
    var known = stems.stream().filter(stem -> !stem.matches().isEmpty()).toList();
    var hits = known.equals(stems) ? hits(known, BooleanClause.Occur.MUST) : List.<Hit>of();
    return hits.isEmpty()
        ? new Answer(words, known, known.isEmpty(), hits(known, BooleanClause.Occur.SHOULD))
        : new Answer(words, known, true, hits);
  }

  private List<Hit> hits(List<Stem> stems, BooleanClause.Occur occur) {
    if (stems.isEmpty()) {
      return List.of();
    }
    var query = new BooleanQuery.Builder();
    for (var stem : stems) {
      query.add(
          new BooleanQuery.Builder()
              .add(best(TITLE, stem), BooleanClause.Occur.SHOULD)
              .add(best(TEXT, stem), BooleanClause.Occur.SHOULD)
              .build(),
          occur);
    }
    try {
      // The searcher's own way to the best results needs threads that a browser does not have.
      var collector = new TopScoreDocCollectorManager(size(), Integer.MAX_VALUE).newCollector();
      searcher.search(query.build(), collector);
      return Arrays.stream(collector.topDocs().scoreDocs)
          .map(found -> new Hit(found.doc, entries.get(found.doc), found.score))
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /// The best of the matches of `stem` in `field`.
  private static Query best(String field, Stem stem) {
    return new DisjunctionMaxQuery(
        stem.matches().stream().map(match -> query(field, match)).toList(), 0);
  }

  private static Query query(String field, Match match) {
    return new BoostQuery(
        new TermQuery(new Term(field, match.term())),
        match.weight() * (field.equals(TITLE) ? IN_TITLE : 1));
  }

  // --- Terms --------------------------------------------------------------------------------

  /// A stem with the terms of the index that start with it or, when none does, those that are
  /// spelled almost like it.
  private Stem stem(String term) {
    try {
      if (term.length() < SHORT) {
        var isThere = terms.docFreq(new Term(TEXT, term)) > 0;
        return new Stem(term, false, isThere ? List.of(new Match(term, SAME)) : List.of());
      }
      var longer = new ArrayList<Match>();
      for (var found : startingWith(term)) {
        longer.add(new Match(found, found.equals(term) ? SAME : LONGER));
      }
      if (!longer.isEmpty()) {
        return new Stem(term, false, List.copyOf(longer));
      }
      for (var edits = 1; edits <= (term.length() < LONG ? 1 : 2); edits++) {
        var close = closeTo(term, edits);
        if (!close.isEmpty()) {
          return new Stem(
              term, true, close.stream().map(found -> new Match(found, CLOSE)).toList());
        }
      }
      return new Stem(term, true, List.of());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private List<String> startingWith(String start) throws IOException {
    var prefix = new BytesRef(start);
    var found = new ArrayList<Common>();
    for (var field : List.of(TITLE, TEXT)) {
      var all = terms.terms(field);
      if (all == null) {
        continue;
      }
      var each = all.iterator();
      var isThere = each.seekCeil(prefix) != TermsEnum.SeekStatus.END;
      while (isThere && startsWith(each.term(), prefix)) {
        found.add(new Common(each.term().utf8ToString(), each.docFreq()));
        isThere = each.next() != null;
      }
    }
    // The stem itself comes first, however rare it is.
    return Stream.concat(
            found.stream().map(Common::term).filter(start::equals), common(found).stream())
        .distinct()
        .limit(MATCHES)
        .toList();
  }

  private static boolean startsWith(BytesRef term, BytesRef start) {
    return term.length >= start.length
        && Arrays.equals(
            term.bytes,
            term.offset,
            term.offset + start.length,
            start.bytes,
            start.offset,
            start.offset + start.length);
  }

  /// The terms that become `term` with `edits` changes and start with the same letter.
  private List<String> closeTo(String term, int edits) throws IOException {
    var first = term.substring(0, term.offsetByCodePoints(0, 1));
    var close =
        new CompiledAutomaton(
            new LevenshteinAutomata(term.substring(first.length()), true).toAutomaton(edits, first),
            true,
            true);
    var found = new ArrayList<Common>();
    for (var field : List.of(TITLE, TEXT)) {
      var all = terms.terms(field);
      if (all == null) {
        continue;
      }
      var each = close.getTermsEnum(all);
      for (var next = each.next(); next != null; next = each.next()) {
        found.add(new Common(next.utf8ToString(), each.docFreq()));
      }
    }
    return common(found);
  }

  /// A term and how many entries have it.
  private record Common(String term, int entries) {}

  private static List<String> common(Collection<Common> terms) {
    return terms.stream()
        .sorted(Comparator.comparingInt(Common::entries).reversed())
        .map(Common::term)
        .distinct()
        .limit(MATCHES)
        .toList();
  }

  // --- Explaining ---------------------------------------------------------------------------

  /// Why `hit` is a result for `answer`.
  Finding explain(Answer answer, Hit hit) {
    var entry = hit.entry();
    var title = marks(answer, entry.title());
    var text = marks(answer, entry.text());
    var reasons = new ArrayList<Reason>();
    for (var stem = 0; stem < answer.stems().size(); stem++) {
      for (var field : List.of(TITLE, TEXT)) {
        var isTitle = field.equals(TITLE);
        var marks = isTitle ? title : text;
        var reason =
            reason(answer, stem, field, isTitle ? entry.title() : entry.text(), marks, hit);
        if (reason != null) {
          reasons.add(reason);
        }
      }
    }
    var excerpt = excerpt(entry.text(), text);
    return new Finding(
        pieces(entry.title(), title, new Range(0, entry.title().length())),
        pieces(entry.text(), text, excerpt),
        List.copyOf(reasons));
  }

  /// A place in a text that has a match of the stem number `stem`.
  private record Mark(int start, int end, int stem, Match match) {}

  private record Range(int start, int end) {}

  private static List<Mark> marks(Answer answer, String text) {
    var marks = new ArrayList<Mark>();
    for (var token : Terms.OF_SITE.of(text)) {
      for (var stem = 0; stem < answer.stems().size(); stem++) {
        for (var match : answer.stems().get(stem).matches()) {
          if (match.term().equals(token.term())) {
            marks.add(new Mark(token.start(), token.end(), stem, match));
          }
        }
      }
    }
    // Of two at the same place, such as a name and its first word, the better match counts.
    marks.sort(
        Comparator.comparingInt(Mark::start)
            .thenComparing(mark -> -mark.match().weight())
            .thenComparing(mark -> -mark.end()));
    return marks;
  }

  /// What the best match of a stem in `field` adds, or `null` when there is none.
  private @Nullable Reason reason(
      Answer answer, int stem, String field, String text, List<Mark> marks, Hit hit) {
    Reason best = null;
    for (var match : answer.stems().get(stem).matches()) {
      var found =
          marks.stream().filter(mark -> mark.stem() == stem && mark.match().equals(match)).toList();
      if (found.isEmpty()) {
        continue;
      }
      var points = points(query(field, match), hit.document());
      if (best == null || points > best.points()) {
        var forms =
            found.stream()
                .map(mark -> text.substring(mark.start(), mark.end()).toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
        best = new Reason(stem, field.equals(TITLE), forms, found.size(), points);
      }
    }
    return best;
  }

  private float points(Query query, int document) {
    try {
      return searcher.explain(query, document).getValue().floatValue();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /// The part of `text` that has the most stems and, among those, the most marks.
  private static Range excerpt(String text, List<Mark> marks) {
    if (text.length() <= EXCERPT) {
      return new Range(0, text.length());
    }
    var start = 0;
    var most = 0L;
    for (var mark : marks) {
      var from = Math.max(0, mark.start() - LEAD);
      var inside =
          marks.stream()
              .filter(each -> each.start() >= from && each.end() <= from + EXCERPT)
              .toList();
      var value = inside.stream().mapToInt(Mark::stem).distinct().count() * 1000 + inside.size();
      if (value > most) {
        most = value;
        start = from;
      }
    }
    // Whole words only.
    start = start == 0 ? 0 : text.indexOf(' ', start) + 1;
    var end = Math.min(text.length(), start + EXCERPT);
    return new Range(start, end == text.length() ? end : text.lastIndexOf(' ', end));
  }

  /// The characters of `text` in `range`, with what is between the marks.
  private static List<Piece> pieces(String text, List<Mark> marks, Range range) {
    var pieces = new ArrayList<Piece>();
    var at = range.start();
    if (at > 0) {
      pieces.add(new Piece("\u2026 ", -1));
    }
    for (var mark : marks) {
      if (mark.start() >= at && mark.end() <= range.end()) {
        if (mark.start() > at) {
          pieces.add(new Piece(text.substring(at, mark.start()), -1));
        }
        pieces.add(new Piece(text.substring(mark.start(), mark.end()), mark.stem()));
        at = mark.end();
      }
    }
    if (at < range.end()) {
      pieces.add(new Piece(text.substring(at, range.end()), -1));
    }
    if (range.end() < text.length()) {
      pieces.add(new Piece(" \u2026", -1));
    }
    return List.copyOf(pieces);
  }
}
