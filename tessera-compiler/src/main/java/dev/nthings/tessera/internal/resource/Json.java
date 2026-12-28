package dev.nthings.tessera.internal.resource;

/// Writes JSON text.
public final class Json {
  private Json() {}

  /// `s` as a quoted JSON string.
  public static String string(String s) {
    var out = new StringBuilder(s.length() + 8).append('"');
    for (var i = 0; i < s.length(); i++) {
      var c = s.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20) {
            out.append("\\u%04x".formatted((int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }
}
