package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.PageAddress;
import java.util.ArrayList;
import java.util.List;

/// An exact, root-relative URL path that a site publishes or serves: a route, a file, a host
/// endpoint or a redirect. Every path the compiler accepts is checked by this one rule.
///
/// The value starts with `/`. No segment is `.` or `..`, and none is empty except a final one, so a
/// path may end in `/`. It holds no `\`, `?`, `#`, `*` or control character. Anything else throws
/// IllegalArgumentException.
public record OutputPath(String value) implements Comparable<OutputPath> {

  public OutputPath {
    if (!value.startsWith("/")) {
      throw invalid(value);
    }
    for (var i = 0; i < value.length(); i++) {
      var c = value.charAt(i);
      if (c < 0x20 || c == 0x7f || c == '\\' || c == '?' || c == '#' || c == '*') {
        throw invalid(value);
      }
    }
    for (int start = 1, end; start < value.length(); start = end + 1) {
      end = value.indexOf('/', start);
      if (end < 0) {
        end = value.length();
      }
      var segment = value.substring(start, end);
      if ((segment.isEmpty() && end < value.length())
          || segment.equals(".")
          || segment.equals("..")) {
        throw invalid(value);
      }
    }
  }

  /// The path `value`, unchanged.
  public static OutputPath of(String value) {
    return new OutputPath(value);
  }

  /// The route path `raw`, normalized: trimmed, with a leading `/`, and without one trailing `/`
  /// except on the root, so `guide/` and `/guide` name the same route.
  public static OutputPath route(String raw) {
    return new OutputPath(normalizeRoute(raw));
  }

  /// [#route(String)]'s normalization without its validation, for looking a route up.
  static String normalizeRoute(String raw) {
    return PageAddress.of(raw).routePath();
  }

  /// Whether the path ends in `/`.
  public boolean isDirectory() {
    return value.endsWith("/");
  }

  /// The directories that hold this path, outermost first: `/a/b/c.js` gives `/a` and `/a/b`.
  public List<OutputPath> parents() {
    var parents = new ArrayList<OutputPath>();
    for (var slash = value.indexOf('/', 1); slash >= 0; slash = value.indexOf('/', slash + 1)) {
      parents.add(new OutputPath(value.substring(0, slash)));
    }
    return List.copyOf(parents);
  }

  @Override
  public int compareTo(OutputPath other) {
    return value.compareTo(other.value);
  }

  @Override
  public String toString() {
    return value;
  }

  private static IllegalArgumentException invalid(String value) {
    return new IllegalArgumentException(
        "Expected an exact root-relative path without empty, . or .. segments: " + value);
  }
}
