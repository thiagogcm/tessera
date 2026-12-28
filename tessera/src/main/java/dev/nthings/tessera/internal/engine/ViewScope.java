package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.internal.foundation.Identifiers;

/// The namespace that generated and scoped DOM ids live in. Each [dev.nthings.tessera.core.Scope]
/// and each keyed child opens one, nested where it is placed, so `domId` joins every enclosing
/// scope id with `--`. `generated` is set when any segment of `domId` came from an encounter-order
/// counter rather than an explicit [dev.nthings.tessera.core.Scope#scopeId]. The page itself is
/// [#ROOT].
public record ViewScope(String domId, boolean generated) {

  public static final ViewScope ROOT = new ViewScope("", false);

  /// The scope of everything a browser root with host id `hostId` renders, live or as its static
  /// fallback, so both give an element the same DOM id. An empty `hostId` is [#ROOT].
  public static ViewScope host(String hostId) {
    return hostId.isEmpty() ? ROOT : ROOT.extend(Identifiers.sanitizeLocalId(hostId), false);
  }

  /// The scope nested inside this one under the sanitized local id `slug`. `generatedSlug` marks
  /// `slug` as assigned by the compiler, which sets [#generated].
  public ViewScope extend(String slug, boolean generatedSlug) {
    return new ViewScope(qualify(slug), generated || generatedSlug);
  }

  /// The DOM id of the sanitized local id `slug` in this scope.
  String qualify(String slug) {
    return domId.isEmpty() ? slug : domId + "--" + slug;
  }
}
