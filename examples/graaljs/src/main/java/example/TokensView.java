package example;

import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.pre;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Tokens;
import java.util.Optional;
import org.graalvm.polyglot.Value;

/// Copy token text and colors while the JavaScript context is open.
final class TokensView {
  private TokensView() {}

  static Optional<IntoElement> render(String language, Value lines) {
    if (lines.isNull()) {
      return Optional.empty();
    }
    var code = code().attr("class", "language-" + language);
    for (long i = 0; i < lines.getArraySize(); i++) {
      if (i > 0) {
        code.child(text("\n"));
      }
      var line = lines.getArrayElement(i);
      for (long j = 0; j < line.getArraySize(); j++) {
        var token = line.getArrayElement(j);
        var variants = token.getMember("variants");
        var color = CssColor.lightDark(color(variants, "light"), color(variants, "dark"));
        code.child(span().textColor(color).text(token.getMember("content").asString()));
      }
    }
    return Optional.of(
        pre(code)
            .p(Tokens.SPACE_4)
            .rounded(Tokens.RADIUS_LG)
            .overflow(Overflow.AUTO)
            .bg(CssColor.lightDark(CssColor.white(), CssColor.parseHex("#24292e").orElseThrow())));
  }

  private static CssColor color(Value variants, String scheme) {
    return CssColor.parseHex(variants.getMember(scheme).getMember("color").asString())
        .orElseThrow();
  }
}
