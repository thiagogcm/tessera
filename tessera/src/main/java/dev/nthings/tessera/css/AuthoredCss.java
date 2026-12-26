package dev.nthings.tessera.css;

/// Structural checks on trusted author input. Catches accidentally closing the surrounding style
/// rule, or swallowing the declarations after it. This is not a CSS sanitizer.
final class AuthoredCss {
  private AuthoredCss() {}

  static void checkValue(String value) {
    if (value.isBlank()) {
      throw new IllegalArgumentException("Expected a CSS value");
    }
    check(value, false);
  }

  static void checkRules(String rules) {
    check(rules, true);
  }

  private static void check(String text, boolean rules) {
    var closers = new StringBuilder();
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '\\' -> {
          if (++i == text.length()) {
            throw new IllegalArgumentException("Incomplete CSS escape");
          }
        }
        case '"', '\'' -> i = endOfString(text, i);
        case '/' -> {
          if (text.startsWith("/*", i)) {
            int end = text.indexOf("*/", i + 2);
            if (end < 0) {
              throw new IllegalArgumentException("Unclosed CSS comment");
            }
            i = end + 1;
          }
        }
        case '(' -> closers.append(')');
        case '[' -> closers.append(']');
        case '{' -> {
          if (!rules) {
            throw new IllegalArgumentException("Unexpected block in CSS value");
          }
          closers.append('}');
        }
        case ')', ']', '}' -> {
          int last = closers.length() - 1;
          if (last < 0 || closers.charAt(last) != c) {
            throw new IllegalArgumentException("Unexpected CSS delimiter: " + c);
          }
          closers.setLength(last);
        }
        case ';', '!' -> {
          if (!rules && closers.isEmpty()) {
            throw new IllegalArgumentException("Expected a single CSS value without priority");
          }
        }
        default -> {}
      }
    }
    if (!closers.isEmpty()) {
      throw new IllegalArgumentException("Unclosed CSS block");
    }
  }

  private static int endOfString(String text, int start) {
    for (int i = start + 1; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == text.charAt(start)) {
        return i;
      }
      if (c == '\n' || c == '\r' || c == '\f') {
        break;
      }
      if (c == '\\') {
        i++;
      }
    }
    throw new IllegalArgumentException("Unclosed CSS string");
  }
}
