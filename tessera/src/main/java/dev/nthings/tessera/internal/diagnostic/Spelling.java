package dev.nthings.tessera.internal.diagnostic;

import java.util.Set;

/// Suggestions for failed lookups only. Never change the target or choose between ties.
public final class Spelling {
  private Spelling() {}

  /// Returns a short hint for a unique close spelling in the destination namespace.
  public static String hint(String kind, String missing, Set<String> candidates) {
    // Bound the cost on pages with large generated indexes or many invalid links.
    if (missing.length() < 3 || missing.length() > 256 || candidates.size() > 4096) {
      return "";
    }
    String match = null;
    for (var candidate : candidates) {
      if (candidate.length() < 3 || !close(missing, candidate)) {
        continue;
      }
      if (match != null) {
        return "";
      }
      match = candidate;
    }
    return match == null ? "" : " Did you mean the " + kind + " '" + match + "'?";
  }

  // A case difference, a single insertion, deletion, substitution or adjacent transposition.
  private static boolean close(String left, String right) {
    if (Math.abs(left.length() - right.length()) > 1) {
      return false;
    }
    if (left.equalsIgnoreCase(right)) {
      return !left.equals(right);
    }
    int end = Math.min(left.length(), right.length());
    int i = 0;
    while (i < end && left.charAt(i) == right.charAt(i)) {
      i++;
    }
    if (left.length() != right.length()) {
      return left.regionMatches(i + left.length() - end, right, i + right.length() - end, end - i);
    }
    return left.regionMatches(i + 1, right, i + 1, end - i - 1)
        || (i + 1 < end
            && left.charAt(i) == right.charAt(i + 1)
            && left.charAt(i + 1) == right.charAt(i)
            && left.regionMatches(i + 2, right, i + 2, end - i - 2));
  }
}
