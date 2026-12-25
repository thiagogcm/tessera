package dev.nthings.site.lab.adf;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// JSON source with the place of every value in it, by JSON Pointer.
///
/// [#format(String)] lays valid JSON out over lines and keeps short arrays and objects on one.
public final class JsonText {

  /// Characters `start` (inclusive) to `end` (exclusive) of the source.
  private record Range(int start, int end) {}

  private static final int LINE = 64;
  private static final Pattern ESCAPE = Pattern.compile("\\\\(u\\p{XDigit}{4}|.)");

  private final String text;
  private final Map<String, Range> ranges;

  private JsonText(String text, Map<String, Range> ranges) {
    this.text = text;
    this.ranges = ranges;
  }

  /// The value at `pointer` as written, or `null` when the source has none or is not valid JSON.
  public @Nullable String source(String pointer) {
    var range = ranges.get(pointer);
    return range == null ? null : text.substring(range.start(), range.end());
  }

  /// The text of the string at `pointer`, or `null` when the source has no string there.
  public @Nullable String string(String pointer) {
    var source = source(pointer);
    if (source == null || !source.startsWith("\"")) {
      return null;
    }
    return ESCAPE
        .matcher(source.substring(1, source.length() - 1))
        .replaceAll(escape -> Matcher.quoteReplacement(unescape(escape.group(1))));
  }

  private static String unescape(String escape) {
    return switch (escape.charAt(0)) {
      case 'b' -> "\b";
      case 'f' -> "\f";
      case 'n' -> "\n";
      case 'r' -> "\r";
      case 't' -> "\t";
      case 'u' -> Character.toString(Integer.parseInt(escape.substring(1), 16));
      default -> escape;
    };
  }

  /// The source as written. Invalid JSON has the ranges read before the error.
  public static JsonText of(String source) {
    var scanner = new Scanner(source);
    try {
      scanner.value("");
    } catch (IndexOutOfBoundsException _) {
      // The ranges found so far still point at the right text.
    }
    return new JsonText(source, scanner.ranges);
  }

  /// `source` laid out over lines. `source` must be valid JSON, such as the output of a writer.
  public static String format(String source) {
    var out = new StringBuilder();
    new Printer(source, out).value(0);
    return out.toString();
  }

  private static final class Scanner {
    private final String source;
    private final Map<String, Range> ranges = new LinkedHashMap<>();
    private int at;

    Scanner(String source) {
      this.source = source;
    }

    void value(String pointer) {
      space();
      var start = at;
      switch (source.charAt(at)) {
        case '{' -> members(pointer);
        case '[' -> elements(pointer);
        case '"' -> string();
        default -> scalar();
      }
      ranges.put(pointer, new Range(start, at));
    }

    private void members(String pointer) {
      at++;
      while (more('}')) {
        var start = at;
        string();
        var key = source.substring(start + 1, at - 1).replace("~", "~0").replace("/", "~1");
        space();
        at++;
        value(pointer + "/" + key);
      }
    }

    private void elements(String pointer) {
      at++;
      for (var index = 0; more(']'); index++) {
        value(pointer + "/" + index);
      }
    }

    /// Moves to the next member or element, or past `close`.
    private boolean more(char close) {
      space();
      if (source.charAt(at) == ',') {
        at++;
        space();
      }
      if (source.charAt(at) == close) {
        at++;
        return false;
      }
      return true;
    }

    private void string() {
      for (at++; source.charAt(at) != '"'; at++) {
        if (source.charAt(at) == '\\') {
          at++;
        }
      }
      at++;
    }

    private void scalar() {
      var start = at;
      while (at < source.length() && ",]} \t\r\n".indexOf(source.charAt(at)) < 0) {
        at++;
      }
      if (at == start) {
        throw new IndexOutOfBoundsException(at);
      }
    }

    private void space() {
      while (" \t\r\n".indexOf(source.charAt(at)) >= 0) {
        at++;
      }
    }
  }

  private static final class Printer {
    private final String source;
    private final StringBuilder out;
    private int at;

    Printer(String source, StringBuilder out) {
      this.source = source;
      this.out = out;
    }

    void value(int indent) {
      var c = source.charAt(at);
      if (c != '{' && c != '[') {
        var end = scalarEnd();
        out.append(source, at, end);
        at = end;
        return;
      }
      var compact = compact(LINE - indent);
      if (compact != null) {
        out.append(compact);
        return;
      }
      var close = c == '{' ? '}' : ']';
      out.append(c);
      at++;
      var separator = "\n";
      while (source.charAt(at) != close) {
        out.append(separator).append(" ".repeat(indent + 2));
        if (c == '{') {
          var end = scalarEnd();
          out.append(source, at, end).append(": ");
          at = end + 1;
        }
        value(indent + 2);
        if (source.charAt(at) == ',') {
          at++;
        }
        separator = ",\n";
      }
      at++;
      out.append('\n').append(" ".repeat(indent)).append(close);
    }

    /// The value at the cursor on one line, moving past it, or `null` when that takes more than
    /// `limit` characters.
    private @Nullable String compact(int limit) {
      var line = new StringBuilder();
      var depth = 0;
      var i = at;
      do {
        var c = source.charAt(i);
        switch (c) {
          case '"' -> {
            var end = stringEnd(i);
            line.append(source, i, end);
            i = end - 1;
          }
          case ',' -> line.append(", ");
          case ':' -> line.append(": ");
          case '{', '[' -> {
            depth++;
            line.append(c);
          }
          case '}', ']' -> {
            depth--;
            line.append(c);
          }
          default -> line.append(c);
        }
        i++;
        if (line.length() > limit) {
          return null;
        }
      } while (depth > 0);
      at = i;
      return line.toString();
    }

    private int scalarEnd() {
      if (source.charAt(at) == '"') {
        return stringEnd(at);
      }
      var end = at;
      while (end < source.length() && ",]}".indexOf(source.charAt(end)) < 0) {
        end++;
      }
      return end;
    }

    private int stringEnd(int start) {
      var i = start + 1;
      while (source.charAt(i) != '"') {
        i += source.charAt(i) == '\\' ? 2 : 1;
      }
      return i + 1;
    }
  }
}
