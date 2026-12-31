package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.internal.page.SizeMeter.PageSizes;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A written page: its HTML, the deployment headers that HTML needs, and the sizes of what it
/// holds, or null when they were not measured.
public record PageHtml(String html, Map<String, String> headers, @Nullable PageSizes sizes) {}
