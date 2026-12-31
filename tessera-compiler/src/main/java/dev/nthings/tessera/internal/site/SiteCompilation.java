package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.page.PublicationSizes;
import dev.nthings.tessera.site.CompiledSite;
import java.util.Map;
import java.util.Optional;

/// A compiled site with the [Evidence] requested for it: the style report of each traced route by
/// path, and the sizes, empty when they were not measured.
public record SiteCompilation(
    CompiledSite site, Map<String, StyleReport> styles, Optional<PublicationSizes> sizes) {}
