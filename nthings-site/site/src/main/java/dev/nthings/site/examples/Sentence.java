package dev.nthings.site.examples;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.EndElementTree;
import com.sun.source.doctree.EntityTree;
import com.sun.source.doctree.IndexTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.LiteralTree;
import com.sun.source.doctree.RawTextTree;
import com.sun.source.doctree.ReturnTree;
import com.sun.source.doctree.StartElementTree;
import com.sun.source.doctree.TextTree;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// The first sentence of a documentation comment, in HTML or in Markdown.
final class Sentence {
  private static final Pattern MARKUP =
      Pattern.compile("(`+)(.+?)\\1|\\[([^\\]]+)\\](?:\\[[^\\]]*\\]|\\([^)]*\\))|\\[([^\\]]+)\\]");

  private final List<Card.Text> pieces = new ArrayList<>();
  private boolean code = false;

  private Sentence() {}

  static List<Card.Text> of(@Nullable DocCommentTree comment) {
    return comment == null ? List.of() : of(comment.getFirstSentence());
  }

  static List<Card.Text> of(List<? extends DocTree> sentence) {
    var pieces = new Sentence();
    sentence.forEach(pieces::add);
    return pieces.joined();
  }

  private void add(DocTree tree) {
    switch (tree) {
      case TextTree text -> add(text.getBody(), code);
      case RawTextTree markdown -> markdown(markdown.getContent());
      case LiteralTree literal ->
          add(literal.getBody().getBody(), literal.getKind() == DocTree.Kind.CODE);
      case LinkTree link when !link.getLabel().isEmpty() -> link.getLabel().forEach(this::add);
      case LinkTree link -> add(reference(link.getReference().getSignature()), true);
      case EntityTree entity -> add(entity(entity.getName().toString()), code);
      case StartElementTree start when start.getName().contentEquals("code") -> code = true;
      case EndElementTree end when end.getName().contentEquals("code") -> code = false;
      case IndexTree index -> add(index.getSearchTerm());
      case ReturnTree returned -> {
        add("Returns ", false);
        returned.getDescription().forEach(this::add);
        add(".", false);
      }
      default -> {}
    }
  }

  private void markdown(String text) {
    var matcher = MARKUP.matcher(text);
    var at = 0;
    while (matcher.find()) {
      add(text.substring(at, matcher.start()), false);
      if (matcher.group(2) != null) {
        add(matcher.group(2), true);
      } else if (matcher.group(3) != null) {
        markdown(matcher.group(3));
      } else {
        add(reference(matcher.group(4)), true);
      }
      at = matcher.end();
    }
    add(text.substring(at), false);
  }

  /// `java.util.List#of(int)` as `List.of(int)`, and `#of` as `of`.
  private static String reference(String signature) {
    return signature
        .replaceAll("\\b(?:[a-z]\\w*\\.)+(?=[A-Z])", "")
        .replaceFirst("^#", "")
        .replace("#", ".");
  }

  private static String entity(String name) {
    return switch (name) {
      case "lt" -> "<";
      case "gt" -> ">";
      case "amp" -> "&";
      case "nbsp" -> " ";
      case "mdash" -> "\u2014";
      default -> "&" + name + ";";
    };
  }

  private void add(String content, boolean code) {
    if (content.isEmpty()) {
      return;
    }
    if (!pieces.isEmpty() && pieces.getLast().code() == code) {
      pieces.set(pieces.size() - 1, new Card.Text(pieces.getLast().content() + content, code));
    } else {
      pieces.add(new Card.Text(content, code));
    }
  }

  private List<Card.Text> joined() {
    var joined = new ArrayList<Card.Text>();
    for (var i = 0; i < pieces.size(); i++) {
      var content = pieces.get(i).content().replaceAll("\\s+", " ");
      content = i == 0 ? content.stripLeading() : content;
      content = i == pieces.size() - 1 ? content.stripTrailing() : content;
      if (!content.isEmpty()) {
        joined.add(new Card.Text(content, pieces.get(i).code()));
      }
    }
    return List.copyOf(joined);
  }
}
