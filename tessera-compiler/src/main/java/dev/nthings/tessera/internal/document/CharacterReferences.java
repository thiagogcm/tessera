package dev.nthings.tessera.internal.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The characters that references such as `&eacute;` stand for in an attribute, as browsers read
/// them.
final class CharacterReferences {
  private static final Pattern REFERENCE =
      Pattern.compile("&(?:#(?:[xX]([0-9a-fA-F]+)|([0-9]+));?|([a-zA-Z][a-zA-Z0-9]*+)(;|(?!=)))");

  private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

  private CharacterReferences() {}

  /// The names of the HTML standard. Those in `unterminated` also count without a semicolon.
  private record Names(Map<String, String> characters, Set<String> unterminated) {
    private static final Names HTML = read();

    /// Each line of the resource holds a name and its code points. A leading `&` marks a name that
    /// counts without a semicolon.
    private static Names read() {
      var characters = new HashMap<String, String>();
      var unterminated = new HashSet<String>();
      try (var input =
          Objects.requireNonNull(
              CharacterReferences.class.getResourceAsStream("character-references.txt"))) {
        new String(input.readAllBytes(), StandardCharsets.US_ASCII)
            .lines()
            .forEach(line -> {
              var bare = line.startsWith("&");
              var space = line.indexOf(' ');
              var name = line.substring(bare ? 1 : 0, space);
              var text = new StringBuilder();
              for (var codePoint : line.substring(space + 1).split(" ", -1)) {
                text.appendCodePoint(Integer.parseInt(codePoint, 16));
              }
              characters.put(name, text.toString());
              if (bare) {
                unterminated.add(name);
              }
            });
      } catch (IOException error) {
        throw new UncheckedIOException(error);
      }
      return new Names(characters, unterminated);
    }
  }

  /// `value` of an attribute with its references replaced. Text that only looks like one, such as
  /// the parameter in `?a=1&copy=2`, stays.
  static String decode(String value) {
    if (value.indexOf('&') < 0) {
      return value;
    }
    return REFERENCE.matcher(value).replaceAll(match -> Matcher.quoteReplacement(character(match)));
  }

  private static String character(MatchResult match) {
    var hexadecimal = match.group(1);
    if (hexadecimal != null) {
      return character(hexadecimal, 16);
    }
    var decimal = match.group(2);
    if (decimal != null) {
      return character(decimal, 10);
    }
    var name = match.group(3);
    var known =
        name != null && (";".equals(match.group(4)) || Names.HTML.unterminated().contains(name))
            ? Names.HTML.characters().get(name)
            : null;
    return known == null ? match.group() : known;
  }

  /// The character with the number `digits`.
  private static String character(String digits, int radix) {
    int codePoint;
    try {
      codePoint = Integer.parseInt(digits, radix);
    } catch (NumberFormatException _) {
      return "\uFFFD"; // Past the last code point.
    }
    if (codePoint >= 0x80 && codePoint < 0xA0) {
      // Browsers read these control characters as the ones of Windows-1252.
      return new String(new byte[] {(byte) codePoint}, WINDOWS_1252);
    }
    var valid =
        codePoint != 0
            && Character.isValidCodePoint(codePoint)
            && Character.getType(codePoint) != Character.SURROGATE;
    return valid ? Character.toString(codePoint) : "\uFFFD";
  }
}
