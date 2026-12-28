package dev.nthings.tessera.site;

/// Same-site speculation through declarative Speculation Rules. Links are prefetched or prerendered
/// on hover or pointer-down (`moderate` eagerness). Links to the endpoints of
/// [SiteDefinition#withDynamicRoutes(String...)] are left out, because requesting one may have an
/// effect, such as signing the visitor out.
public enum LinkSpeculation {
  /// Emits no speculation rules.
  NONE,
  /// Prefetches same-site links with `moderate` eagerness.
  PREFETCH,
  /// Prerenders same-site links with `moderate` eagerness.
  PRERENDER
}
