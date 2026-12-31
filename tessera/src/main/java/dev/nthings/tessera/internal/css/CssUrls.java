package dev.nthings.tessera.internal.css;

import dev.nthings.tessera.internal.foundation.BasePath;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.owasp.encoder.Encode;

/// Writes image URLs into CSS and finds them again, so a site can check them and publish them under
/// its base path. The encoder escapes every `/`, which authored CSS writes as it is: only URLs
/// written here are found.
public final class CssUrls {
  private static final String SLASH = "\\2f";

  /// A quoted URL that starts with an escaped `/`.
  private static final Pattern ROOT_RELATIVE =
      Pattern.compile("url\\(\"(" + Pattern.quote(SLASH) + "[^\"]*)\"\\)");

  /// The start of a quoted URL whose path starts at the site root: one escaped `/`, not two.
  private static final Pattern SITE_ROOT = Pattern.compile("url\\(\"(?=\\\\2f(?!\\\\2f))");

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

  /// Backend-facing: `css` as a site published under `base` emits it, with that path added to each
  /// URL that [#write(String)] put there and that starts at the site root.
  public static String publish(String css, BasePath base) {
    return base.isEmpty() || !css.contains(SLASH)
        ? css
        : SITE_ROOT
            .matcher(css)
            .replaceAll(Matcher.quoteReplacement("url(\"" + Encode.forCssString(base.value())));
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
