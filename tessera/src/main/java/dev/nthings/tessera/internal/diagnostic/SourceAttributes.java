package dev.nthings.tessera.internal.diagnostic;

import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import dev.nthings.tessera.diagnostic.StyleRule;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Inspection-only attributes shared by static compilation and live reconciliation. A static page
/// carries its own sites. A live image interns the same descriptors in the document.
public final class SourceAttributes {
  private final Map<String, String> attrs;

  public SourceAttributes(Map<String, String> attrs, @Nullable SourceLocation source) {
    this.attrs = attrs;
    var provenance = source == null ? null : source.provenance();
    if (source == null || provenance == null) {
      return;
    }
    attrs.put(
        "data-tessera-origin",
        String.join(
            "|",
            site(provenance.application()),
            site(provenance.renderer()),
            site(provenance.dimensions()),
            site(provenance.placement()),
            site(provenance.caller()),
            site(provenance.placementCaller())));
  }

  private static String site(@Nullable CallSite site) {
    if (site == null) {
      return "";
    }
    return WebImageCapture.enabled() ? WebImageCapture.reference(site) : descriptor(site);
  }

  static String descriptor(CallSite site) {
    return site.type() + "#" + site.member() + "@" + site.file() + ":" + site.line();
  }

  /// Bind writes to this placement before deduplication. Do not infer a line from a shared utility
  /// name. Only direct declarations can be verified without interpreting nesting.
  public void declarations(String key, List<StyleRule> rules) {
    var text = new StringBuilder();
    for (var rule : rules) {
      if (!rule.path().isEmpty()) {
        continue;
      }
      for (var write : rule.declarations()) {
        var source = write.source();
        var provenance = source == null ? null : source.provenance();
        if (provenance == null || !single(write.value()) || !single(write.property())) {
          continue;
        }
        var writer =
            provenance.renderer() == null ? provenance.application() : provenance.renderer();
        if (writer != null) {
          text.append(write.property())
              .append('\t')
              .append(write.value())
              .append('\t')
              .append(site(writer))
              .append('\n');
        }
      }
    }
    if (!text.isEmpty()) {
      attrs.put("data-tessera-writes", key + "\n" + text);
    }
  }

  private static boolean single(String text) {
    return text.indexOf('\t') < 0 && text.indexOf('\n') < 0 && text.indexOf('\r') < 0;
  }
}
