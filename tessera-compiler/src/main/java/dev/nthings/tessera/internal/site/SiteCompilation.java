package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.site.CompiledSite;
import java.util.Map;

/// A compiled site and the style report of each traced route, by route path.
public record SiteCompilation(CompiledSite site, Map<String, StyleReport> styles) {}
