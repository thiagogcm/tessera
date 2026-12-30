package dev.nthings.tessera.internal.resource;

/// Writes JSON text.
public final class Json {
  private Json() {}

  /// `s` as a quoted JSON string.
  public static String string(String s) {
    var out = new StringBuilder(s.length() + 8).append('"');
    var copied = 0;
    for (var i = 0; i < s.length(); i++) {
      var c = s.charAt(i);
      if (c >= 0x20 && c != '"' && c != '\\') {
        continue;
      }
      out.append(s, copied, i);
      copied = i + 1;
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> out.append("\\u%04x".formatted((int) c));
      }
    }
    return out.append(s, copied, s.length()).append('"').toString();
  }
}
