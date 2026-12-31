package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PublicationSizes;
import java.util.Optional;

/// A compiled page and its sizes, empty when they were not measured.
public record PageCompilation(CompiledPage page, Optional<PublicationSizes> sizes) {}
