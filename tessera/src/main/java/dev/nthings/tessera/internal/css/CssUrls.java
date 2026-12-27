package dev.nthings.tessera.internal.css;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.owasp.encoder.Encode;

/// Writes image URLs into CSS and reads them back, so site compilation can check them. The encoder
/// escapes every `/`, which authored CSS writes as it is: only URLs written here are read back.
public final class CssUrls {
  private static final String SLASH = "\\2f";

  /// A quoted URL that starts with an escaped `/`.
  private static final Pattern ROOT_RELATIVE =
      Pattern.compile("url\\(\"(" + Pattern.quote(SLASH) + "[^\"]*)\"\\)");

  /// An escape: up to six hexadecimal digits and the one space that may end them.
  private static final Pattern ESCAPE = Pattern.compile("\\\\([0-9a-fA-F]{1,6}) ?");

  private CssUrls() {}

  /// `url("...")` with `url` escaped for a quoted CSS string.
  public static String write(String url) {
    return "url(\"" + Encode.forCssString(url) + "\")";
  }

  /// The URLs starting with `/` that [#write(String)] put in `css`, in order.
  static List<String> rootRelative(String css) {
    if (!css.contains(SLASH)) {
      return List.of();
    }
    var urls = new ArrayList<String>();
    var matcher = ROOT_RELATIVE.matcher(css);
    while (matcher.find()) {
      urls.add(unescape(Objects.requireNonNull(matcher.group(1))));
    }
    return urls;
  }

  private static String unescape(String text) {
    return ESCAPE
        .matcher(text)
        .replaceAll(escape -> {
          var digits = Objects.requireNonNull(escape.group(1));
          return Matcher.quoteReplacement(Character.toString(Integer.parseInt(digits, 16)));
        });
  }
}
