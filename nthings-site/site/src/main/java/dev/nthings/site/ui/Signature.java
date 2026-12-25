package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.regex.Pattern;

/// A Java declaration in the colors of code.
record Signature(String text) implements Scope {
  private static final Pattern WORD =
      Pattern.compile(
          "(?<keyword>\\b(?:static|sealed|class|interface|record|enum|extends|super|throws|void"
              + "|boolean|byte|short|char|int|long|float|double)\\b)"
              + "|(?<meta>@\\w+)|(?<type>\\b[A-Z]\\w*\\b)");

  @Override
  public String scopeName() {
    return "signature";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.fontFamily(Tokens.FONT_MONO)
                .fontStretch(80)
                .whiteSpace(WhiteSpace.PRE_WRAP)
                .overflowWrapAnywhere())
        .select(":scope .keyword", s -> s.textColor(Tokens.SYNTAX_KEYWORD))
        .select(":scope .type", s -> s.textColor(Tokens.SYNTAX_TYPE))
        .select(":scope .meta", s -> s.textColor(Tokens.SYNTAX_META));
  }

  @Override
  public TagElement expand(ViewContext context) {
    var code = code();
    var matcher = WORD.matcher(text);
    var at = 0;
    while (matcher.find()) {
      code.child(plain(at, matcher.start()));
      var kind =
          matcher.group("keyword") != null
              ? "keyword"
              : matcher.group("type") != null ? "type" : "meta";
      code.child(span(matcher.group()).attr("class", kind));
      at = matcher.end();
    }
    return code.child(plain(at, text.length()));
  }

  private IntoElement plain(int start, int end) {
    return Elements.text(text.substring(start, end));
  }
}
