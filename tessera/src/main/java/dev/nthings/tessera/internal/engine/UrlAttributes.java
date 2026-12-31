package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.foundation.BasePath;
import java.util.ArrayList;
import java.util.List;

/// The URLs in the attributes of linked content.
public final class UrlAttributes {
  private UrlAttributes() {}

  /// Backend-facing: the `value` to emit for the attribute `name` on a site published under `base`.
  public static String publish(String name, String value, BasePath base) {
    if (base.isEmpty() || !TagData.URL_ATTRIBUTES.contains(name)) {
      return value;
    }
    if (!isSourceSet(name)) {
      return base.url(value);
    }
    var published = new StringBuilder(value.length());
    var copied = 0;
    for (var candidate : candidates(value)) {
      published.append(value, copied, candidate.start()).append(base.url(candidate.url()));
      copied = candidate.end();
    }
    return published.append(value, copied, value.length()).toString();
  }

  /// Whether the attribute `name` holds a list of image candidates instead of one URL.
  static boolean isSourceSet(String name) {
    return name.equals("srcset") || name.equals("imagesrcset");
  }

  /// The URL of an image candidate, at `start` until `end` of its source set.
  record Candidate(String url, int start, int end) {}

  /// The URLs of `sourceSet` in order. HTML takes the whole non-whitespace token as the URL, so a
  /// comma inside a URL (including a data URL) is significant. A trailing comma ends a bare
  /// candidate.
  static List<Candidate> candidates(String sourceSet) {
    var candidates = new ArrayList<Candidate>();
    int index = 0;
    while (index < sourceSet.length()) {
      char first = sourceSet.charAt(index);
      if (first == ',' || htmlSpace(first)) {
        index++;
        continue;
      }
      int start = index;
      while (index < sourceSet.length() && !htmlSpace(sourceSet.charAt(index))) {
        index++;
      }
      int end = index;
      while (sourceSet.charAt(end - 1) == ',') {
        end--;
      }
      candidates.add(new Candidate(sourceSet.substring(start, end), start, end));
      if (end == index) {
        // Skip descriptors to the next comma outside parentheses.
        boolean inParens = false;
        while (index < sourceSet.length()) {
          char ch = sourceSet.charAt(index++);
          if (ch == ',' && !inParens) {
            break;
          }
          if (ch == '(' || ch == ')') {
            inParens = ch == '(';
          }
        }
      }
    }
    return candidates;
  }

  private static boolean htmlSpace(char ch) {
    return ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' || ch == '\f';
  }
}
