package dev.nthings.tessera.internal.page;

import org.jspecify.annotations.Nullable;
import org.owasp.encoder.Encode;

/// Writes text into HTML as the OWASP encoder does. The encoder's string API allocates 6 KB of
/// buffers for each text it changes, so ordinary text is escaped straight into the output here. A
/// text with any character that the encoder might replace for another reason is left to the
/// encoder.
final class HtmlEscape {
  private HtmlEscape() {}

  /// Appends `text` as the content of an element.
  static void content(String text, StringBuilder out) {
    if (isOrdinary(text)) {
      escape(text, false, out);
    } else {
      out.append(Encode.forHtmlContent(text));
    }
  }

  /// Appends `text` as a quoted attribute value. A carriage return becomes a character reference,
  /// which survives HTML's line-ending normalization.
  static void attribute(String text, StringBuilder out) {
    if (isOrdinary(text)) {
      escape(text, true, out);
    } else {
      out.append(Encode.forHtmlAttribute(text).replace("\r", "&#13;"));
    }
  }

  /// Whether `text` has only characters that are valid in HTML and have no special encoding: no
  /// control characters, line separators, surrogates, or anything after them.
  private static boolean isOrdinary(String text) {
    for (var i = 0; i < text.length(); i++) {
      var c = text.charAt(i);
      var ordinary =
          c < 0x7f
              ? c >= ' ' || c == '\t' || c == '\n' || c == '\r'
              : c >= 0xa0 && c < Character.MIN_SURROGATE && c != 0x2028 && c != 0x2029;
      if (!ordinary) {
        return false;
      }
    }
    return true;
  }

  private static void escape(String text, boolean attribute, StringBuilder out) {
    var copied = 0;
    for (var i = 0; i < text.length(); i++) {
      var reference = reference(text.charAt(i), attribute);
      if (reference != null) {
        out.append(text, copied, i).append(reference);
        copied = i + 1;
      }
    }
    out.append(text, copied, text.length());
  }

  private static @Nullable String reference(char c, boolean attribute) {
    return switch (c) {
      case '&' -> "&amp;";
      case '<' -> "&lt;";
      case '>' -> attribute ? null : "&gt;";
      case '"' -> attribute ? "&#34;" : null;
      case '\'' -> attribute ? "&#39;" : null;
      case '\r' -> attribute ? "&#13;" : null;
      default -> null;
    };
  }
}
