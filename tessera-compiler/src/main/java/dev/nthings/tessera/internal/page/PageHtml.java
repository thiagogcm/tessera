package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.page.EmbeddedResource;
import java.util.List;
import java.util.Map;

/// A written page: its HTML, the deployment headers that HTML needs, and the payloads it holds.
public record PageHtml(String html, Map<String, String> headers, List<EmbeddedResource> embedded) {}
