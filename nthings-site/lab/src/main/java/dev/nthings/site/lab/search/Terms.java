package dev.nthings.site.lab.search;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.CharArraySet;
import org.apache.lucene.analysis.LowerCaseFilter;
import org.apache.lucene.analysis.StopFilter;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.core.FlattenGraphFilter;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.en.PorterStemFilter;
import org.apache.lucene.analysis.miscellaneous.WordDelimiterGraphFilter;
import org.apache.lucene.analysis.miscellaneous.WordDelimiterIterator;
import org.apache.lucene.analysis.standard.StandardTokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.KeywordAttributeImpl;
import org.apache.lucene.analysis.tokenattributes.OffsetAttribute;
import org.apache.lucene.analysis.tokenattributes.PackedTokenAttributeImpl;
import org.apache.lucene.util.Attribute;
import org.apache.lucene.util.AttributeFactory;
import org.apache.lucene.util.AttributeImpl;

/// Cuts text into the terms that the index holds: words without their endings, and the words inside
/// a Java name, so that `span` and `exporter` find `SpanExporter`.
final class Terms extends Analyzer {

  /// A term and the characters of the text it stands for, `start` (inclusive) to `end` (exclusive).
  record Token(String term, int start, int end) {}

  /// Creates the attributes of a token without reflection, which a browser image would have to be
  /// told about.
  private static final AttributeFactory ATTRIBUTES =
      new AttributeFactory() {
        @Override
        public AttributeImpl createAttributeInstance(Class<? extends Attribute> type) {
          return type.isAssignableFrom(PackedTokenAttributeImpl.class)
              ? new PackedTokenAttributeImpl()
              : new KeywordAttributeImpl();
        }
      };

  /// The words that a question is made of, besides those that are too common in any text.
  private static final List<String> QUESTION =
      List.of(
          "how", "what", "when", "where", "which", "who", "why", "do", "does", "can", "i", "me",
          "my", "we", "you", "your");

  /// For the texts of the site. A Java name also counts as one word, written together.
  static final Terms OF_SITE =
      new Terms(WordDelimiterGraphFilter.CATENATE_ALL, EnglishAnalyzer.ENGLISH_STOP_WORDS_SET);

  /// For a query, where each word inside a name has to be found.
  static final Terms OF_QUERY = new Terms(0, inQuestions());

  private final int flags;
  private final CharArraySet common;

  private Terms(int flags, CharArraySet common) {
    this.common = common;
    this.flags =
        flags
            | WordDelimiterGraphFilter.GENERATE_WORD_PARTS
            | WordDelimiterGraphFilter.GENERATE_NUMBER_PARTS
            | WordDelimiterGraphFilter.SPLIT_ON_CASE_CHANGE
            | WordDelimiterGraphFilter.STEM_ENGLISH_POSSESSIVE;
  }

  private static CharArraySet inQuestions() {
    var common = new CharArraySet(QUESTION, false);
    common.addAll(EnglishAnalyzer.ENGLISH_STOP_WORDS_SET);
    return common;
  }

  @Override
  protected TokenStreamComponents createComponents(String field) {
    var source = new StandardTokenizer(ATTRIBUTES);
    TokenStream words =
        new WordDelimiterGraphFilter(
            source, true, WordDelimiterIterator.DEFAULT_WORD_DELIM_TABLE, flags, null);
    words = new FlattenGraphFilter(words);
    words = new LowerCaseFilter(words);
    words = new StopFilter(words, common);
    return new TokenStreamComponents(source, new PorterStemFilter(words));
  }

  List<Token> of(String text) {
    var tokens = new ArrayList<Token>();
    try (var stream = tokenStream("", text)) {
      var term = stream.addAttribute(CharTermAttribute.class);
      var offset = stream.addAttribute(OffsetAttribute.class);
      stream.reset();
      while (stream.incrementToken()) {
        tokens.add(new Token(term.toString(), offset.startOffset(), offset.endOffset()));
      }
      stream.end();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return tokens;
  }
}
