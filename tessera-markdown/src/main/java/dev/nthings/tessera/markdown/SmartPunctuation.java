package dev.nthings.tessera.markdown;

import java.util.regex.Pattern;
import org.commonmark.node.Block;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;

/// Typographic punctuation for one text run: curly quotes, en and em dashes, and ellipses.
final class SmartPunctuation {

  /// Raw inline HTML whose text is code. Group 1 is `/` in an end tag.
  private static final Pattern CODE_TAG =
      Pattern.compile(
          "<(/?)(?:code|kbd|samp|pre|script|style)\\b.*",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private static final Pattern LINE_BREAK_TAG =
      Pattern.compile("<br\\b.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  private SmartPunctuation() {}

  /// The literal of `text` with typographic punctuation. The text of a bare URL and of raw code
  /// elements stays as written.
  static String apply(Text text) {
    var literal = text.getLiteral();
    return isUrl(text) || isRawCode(text)
        ? literal
        : apply(literal, beside(text, true), beside(text, false));
  }

  /// `before` and `after` are the characters around the run, or spaces at the edge of its line.
  private static String apply(String text, char before, char after) {
    var out = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (text.startsWith("---", i)) {
        out.append('—');
        i += 2;
      } else if (text.startsWith("--", i)) {
        out.append('–');
        i += 1;
      } else if (text.startsWith("...", i)) {
        out.append('…');
        i += 2;
      } else if (c == '"' || c == '\'') {
        boolean opens =
            opensAfter(out.isEmpty() ? before : out.charAt(out.length() - 1))
                && !isSpace(i + 1 < text.length() ? text.charAt(i + 1) : after);
        if (c == '"') {
          out.append(opens ? '“' : '”');
        } else {
          out.append(opens ? '‘' : '’');
        }
      } else {
        out.append(c);
      }
    }
    return out.toString();
  }

  /// A quote opens after a space, an opening bracket, a dash or another opening quote. Everything
  /// else, apostrophes included, closes.
  private static boolean opensAfter(char previous) {
    return isSpace(previous) || "([{—–“‘".indexOf(previous) >= 0;
  }

  private static boolean isSpace(char c) {
    return Character.isWhitespace(c) || Character.isSpaceChar(c);
  }

  /// An autolink repeats its text as its destination, after a scheme for `www.` and email links.
  private static boolean isUrl(Text text) {
    return text.getParent() instanceof Link link
        && link.getDestination().endsWith(text.getLiteral());
  }

  private static boolean isRawCode(Text text) {
    for (var node = text.getPrevious(); node != null; node = node.getPrevious()) {
      if (node instanceof HtmlInline html) {
        var tag = CODE_TAG.matcher(html.getLiteral());
        if (tag.matches()) {
          return tag.group(1).isEmpty();
        }
      }
    }
    return false;
  }

  /// The character a reader sees beside `text`, looking through inline markup. A line break or the
  /// edge of the block counts as a space, and inline code or an image as a letter.
  private static char beside(Text text, boolean before) {
    Node node = text;
    while (true) {
      var next = before ? node.getPrevious() : node.getNext();
      if (next == null) {
        node = node.getParent();
        if (node == null || node instanceof Block) {
          return ' ';
        }
        continue;
      }
      while (!(next instanceof Image) && next.getFirstChild() != null) {
        next = before ? next.getLastChild() : next.getFirstChild();
      }
      switch (next) {
        case SoftLineBreak _, HardLineBreak _ -> {
          return ' ';
        }
        case HtmlInline html when LINE_BREAK_TAG.matcher(html.getLiteral()).matches() -> {
          return ' ';
        }
        case HtmlInline _ -> node = next;
        case Text run when !run.getLiteral().isEmpty() -> {
          var literal = run.getLiteral();
          return literal.charAt(before ? literal.length() - 1 : 0);
        }
        default -> {
          return 'x';
        }
      }
    }
  }
}
