import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON reader for ADF fixtures. */
final class Json {
  private final String text;
  private int index;

  private Json(String text) {
    this.text = text;
  }

  static Object parse(String text) {
    var parser = new Json(text);
    var value = parser.readValue();
    parser.skipWhitespace();
    if (parser.index != text.length()) {
      throw new IllegalArgumentException("Trailing JSON at " + parser.index);
    }
    return value;
  }

  @SuppressWarnings("unchecked")
  static Map<String, Object> object(Object value) {
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  static List<Object> array(Object value) {
    return (List<Object>) value;
  }

  static String string(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private Object readValue() {
    skipWhitespace();
    if (index >= text.length()) {
      throw new IllegalArgumentException("Unexpected end of JSON");
    }
    var c = text.charAt(index);
    return switch (c) {
      case '{' -> readObject();
      case '[' -> readArray();
      case '"' -> readString();
      case 't' -> readLiteral("true", Boolean.TRUE);
      case 'f' -> readLiteral("false", Boolean.FALSE);
      case 'n' -> readLiteral("null", null);
      default -> readNumber();
    };
  }

  private Map<String, Object> readObject() {
    expect('{');
    var map = new LinkedHashMap<String, Object>();
    skipWhitespace();
    if (peek('}')) {
      index++;
      return map;
    }
    while (true) {
      skipWhitespace();
      var key = readString();
      skipWhitespace();
      expect(':');
      map.put(key, readValue());
      skipWhitespace();
      if (peek('}')) {
        index++;
        return map;
      }
      expect(',');
    }
  }

  private List<Object> readArray() {
    expect('[');
    var list = new ArrayList<>();
    skipWhitespace();
    if (peek(']')) {
      index++;
      return list;
    }
    while (true) {
      list.add(readValue());
      skipWhitespace();
      if (peek(']')) {
        index++;
        return list;
      }
      expect(',');
    }
  }

  private String readString() {
    expect('"');
    var builder = new StringBuilder();
    while (index < text.length()) {
      var c = text.charAt(index++);
      if (c == '"') {
        return builder.toString();
      }
      if (c == '\\') {
        if (index >= text.length()) {
          throw new IllegalArgumentException("Unterminated escape");
        }
        var esc = text.charAt(index++);
        builder.append(
            switch (esc) {
              case '"', '\\', '/' -> esc;
              case 'b' -> '\b';
              case 'f' -> '\f';
              case 'n' -> '\n';
              case 'r' -> '\r';
              case 't' -> '\t';
              case 'u' -> readHex();
              default -> throw new IllegalArgumentException("Bad escape \\" + esc);
            });
      } else {
        builder.append(c);
      }
    }
    throw new IllegalArgumentException("Unterminated string");
  }

  private char readHex() {
    if (index + 4 > text.length()) {
      throw new IllegalArgumentException("Bad unicode escape");
    }
    var value = Integer.parseInt(text.substring(index, index + 4), 16);
    index += 4;
    return (char) value;
  }

  private Object readNumber() {
    var start = index;
    if (peek('-')) {
      index++;
    }
    while (index < text.length() && isNumberChar(text.charAt(index))) {
      index++;
    }
    var raw = text.substring(start, index);
    if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
      return Double.parseDouble(raw);
    }
    try {
      return Long.parseLong(raw);
    } catch (NumberFormatException ignored) {
      return Double.parseDouble(raw);
    }
  }

  private Object readLiteral(String literal, Object value) {
    if (!text.startsWith(literal, index)) {
      throw new IllegalArgumentException("Expected " + literal + " at " + index);
    }
    index += literal.length();
    return value;
  }

  private void skipWhitespace() {
    while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
      index++;
    }
  }

  private void expect(char c) {
    skipWhitespace();
    if (index >= text.length() || text.charAt(index) != c) {
      throw new IllegalArgumentException("Expected '" + c + "' at " + index);
    }
    index++;
  }

  private boolean peek(char c) {
    return index < text.length() && text.charAt(index) == c;
  }

  private static boolean isNumberChar(char c) {
    return (c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-';
  }
}
