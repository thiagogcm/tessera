package dev.nthings.tessera.internal.document;

import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.engine.LinkedNode.RawTag;
import dev.nthings.tessera.internal.engine.UrlAttributes;
import dev.nthings.tessera.internal.foundation.BasePath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/// Reads the start tags of trusted HTML, which may be a fragment that opens or closes elements of
/// its surroundings. Comments and the content of elements such as `<script>` hold no tags, and that
/// of a `<template>` is not part of the page.
public final class RawHtml {
  /// Elements whose content is text up to their end tag.
  private static final Set<String> OPAQUE =
      Set.of("script", "style", "textarea", "title", "iframe", "xmp", "noembed", "noframes");

  private final String html;
  private int index;

  private RawHtml(String html) {
    this.html = html;
  }

  /// An attribute whose value, still encoded, spans `start` to `end` of the HTML.
  private record Attribute(int start, int end, boolean quoted) {
    String value(String html) {
      return CharacterReferences.decode(html.substring(start, end));
    }
  }

  /// The start tags of `html` that have attributes, in order. `components` is the path of the
  /// components around it and `source` its position, if known.
  public static List<RawTag> tags(
      String html, List<String> components, @Nullable SourceLocation source) {
    var tags = new ArrayList<RawTag>();
    new RawHtml(html)
        .scan((name, attributes) -> {
          if (!attributes.isEmpty()) {
            var values = new LinkedHashMap<String, String>();
            attributes.forEach((attribute, span) -> values.put(attribute, span.value(html)));
            var location = new Location(null, null, components, name, values.get("id"), source);
            tags.add(new RawTag(name, values, location));
          }
        });
    return tags;
  }

  /// `html` as emitted on a site published under `base`, which its URLs gain like any other.
  public static String publish(String html, BasePath base) {
    if (base.isEmpty()) {
      return html;
    }
    var published = new StringBuilder(html.length());
    var copied = new int[1];
    new RawHtml(html)
        .scan((_, attributes) ->
            attributes.forEach((attribute, span) -> {
              var value = span.value(html);
              var url = UrlAttributes.publish(attribute, value, base);
              if (!url.equals(value)) {
                var quote = span.quoted() ? "" : "\"";
                published
                    .append(html, copied[0], span.start())
                    .append(quote)
                    .append(url.replace("&", "&amp;").replace("\"", "&quot;").replace("'", "&#39;"))
                    .append(quote);
                copied[0] = span.end();
              }
            }));
    return published.append(html, copied[0], html.length()).toString();
  }

  /// Passes the lowercase name and the attributes of each start tag to `visitor`, except for tags
  /// in a `<template>`.
  private void scan(BiConsumer<String, Map<String, Attribute>> visitor) {
    var templates = 0;
    while ((index = html.indexOf('<', index)) >= 0) {
      if (html.startsWith("<!--", index)) {
        skipPast("-->", index + 2);
      } else if (index + 1 < html.length() && isLetter(html.charAt(index + 1))) {
        index++;
        var name = until(" \t\n\r\f/>").toLowerCase(Locale.ROOT);
        var attributes = attributes();
        if (index >= html.length()) {
          return; // The tag never ends, so it is no tag.
        }
        index++;
        if (templates == 0) {
          visitor.accept(name, attributes);
        }
        if (name.equals("template")) {
          templates++;
        } else if (OPAQUE.contains(name)) {
          skipContent(name);
        }
      } else if (index + 1 < html.length() && "/!?".indexOf(html.charAt(index + 1)) >= 0) {
        if (templates > 0 && atEndTag("template")) {
          templates--;
        }
        skipPast(">", index);
      } else {
        index++;
      }
    }
  }

  /// Reads up to the `>` of the open tag, or to the end of the HTML without one. The first of two
  /// attributes with one name counts.
  private Map<String, Attribute> attributes() {
    var attributes = new LinkedHashMap<String, Attribute>();
    while (true) {
      skip(" \t\n\r\f/");
      if (index >= html.length() || html.charAt(index) == '>') {
        return attributes;
      }
      var nameStart = index++;
      until(" \t\n\r\f/>=");
      var name = html.substring(nameStart, index).toLowerCase(Locale.ROOT);
      var nameEnd = index;
      skip(" \t\n\r\f");
      if (index >= html.length() || html.charAt(index) != '=') {
        attributes.putIfAbsent(name, new Attribute(nameEnd, nameEnd, false));
        continue;
      }
      index++;
      skip(" \t\n\r\f");
      var quote = index < html.length() ? html.charAt(index) : '>';
      if (quote == '"' || quote == '\'') {
        index++;
        var start = index;
        until(String.valueOf(quote));
        attributes.putIfAbsent(name, new Attribute(start, index, true));
        index++;
      } else {
        var start = index;
        until(" \t\n\r\f>");
        attributes.putIfAbsent(name, new Attribute(start, index, false));
      }
    }
  }

  /// Moves to the end tag of `name`, or to the end of the HTML without one.
  private void skipContent(String name) {
    while (index < html.length() && !atEndTag(name)) {
      index++;
    }
  }

  private boolean atEndTag(String name) {
    var end = index + 2 + name.length();
    return html.startsWith("</", index)
        && html.regionMatches(true, index + 2, name, 0, name.length())
        && (end >= html.length() || " \t\n\r\f/>".indexOf(html.charAt(end)) >= 0);
  }

  private void skipPast(String delimiter, int from) {
    var end = html.indexOf(delimiter, from);
    index = end < 0 ? html.length() : end + delimiter.length();
  }

  private void skip(String characters) {
    while (index < html.length() && characters.indexOf(html.charAt(index)) >= 0) {
      index++;
    }
  }

  /// Moves to the next of `delimiters` or the end of the HTML, and returns the text before it.
  private String until(String delimiters) {
    var start = index;
    while (index < html.length() && delimiters.indexOf(html.charAt(index)) < 0) {
      index++;
    }
    return html.substring(start, index);
  }

  private static boolean isLetter(char ch) {
    return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
  }
}
