package dev.nthings.tessera.internal.page;

/// A registered navigation heading with its resolved DOM id, for the search index.
public record PageHeading(String domId, String title, int level) {}
