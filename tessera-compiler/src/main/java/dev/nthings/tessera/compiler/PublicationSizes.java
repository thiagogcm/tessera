package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.WasmActivation;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Bytes published by a single compilation. [#files()] lists every output largest first, with ties
/// ordered by path. [#totalBytes()] is the sum of the UTF-8 HTML and all external files, including
/// deployment metadata. A shared path counts once. Two paths with identical content count twice.
///
/// [#embedded()] explains bytes already in the HTML, largest first. [#bundles()] describes when
/// browser applications can start. Measure actual network transfer in a browser.
public record PublicationSizes(
    long htmlBytes,
    long externalBytes,
    long totalBytes,
    List<File> files,
    List<Embedded> embedded,
    List<Bundle> bundles) {
  public PublicationSizes {
    files = List.copyOf(files);
    embedded = List.copyOf(embedded);
    bundles = List.copyOf(bundles);
  }

  /// The totals, files, embedded payloads and activation hints in plain text.
  public String toText() {
    var out = new StringBuilder();
    out.append(totalBytes)
        .append(" bytes published (")
        .append(htmlBytes)
        .append(" HTML, ")
        .append(externalBytes)
        .append(" external)");
    out.append("\nFiles by size, largest first");
    for (var file : files) {
      out.append("\n  ").append(file.bytes()).append(file.html() ? "  HTML" : "  asset");
      if (file.path() != null) {
        out.append("  ").append(file.path());
      }
    }
    if (!embedded.isEmpty()) {
      out.append("\nEmbedded bytes already in HTML");
      for (var item : embedded) {
        out.append("\n  ")
            .append(item.bytes())
            .append("  ")
            .append(item.kind())
            .append("  ")
            .append(item.name())
            .append(" (")
            .append(item.sourceBytes())
            .append(" source bytes)");
        if (item.page() != null) {
          out.append(" in ").append(item.page());
        }
      }
    }
    if (!bundles.isEmpty()) {
      out.append("\nWeb Image activation hints");
      for (var bundle : bundles) {
        out.append("\n  ");
        if (bundle.page() != null) {
          out.append(bundle.page()).append("  ");
        }
        out.append(bundle.entry())
            .append("  ")
            .append(bundle.triggers().stream().map(Enum::name).collect(Collectors.joining(" or ")))
            .append("  ")
            .append(bundle.activationBytes())
            .append(" external activation bytes");
        bundle
            .resources()
            .forEach((id, path) ->
                out.append("\n    ")
                    .append(id)
                    .append(id.equals("bootstrap") ? " on load  " : "  ")
                    .append(path));
      }
    }
    return out.toString();
  }

  /// One emitted file. The path is root-relative, or null for a standalone HTML document whose
  /// destination the caller chooses.
  public record File(@Nullable String path, long bytes, boolean html) {}

  public enum Kind {
    STYLE,
    SCRIPT,
    WASM
  }

  /// A payload inside `page` (null for a standalone document). `bytes` measures the body after HTML
  /// escaping or gzip and Base64 encoding, excluding the surrounding tags. `sourceBytes` measures
  /// the original resource or generated text before that encoding. An import map includes its
  /// module URLs. Trusted raw HTML remains opaque.
  public record Embedded(
      @Nullable String page, Kind kind, String name, long bytes, long sourceBytes) {}

  /// One entry on one page (null for a standalone document). Resource IDs map to output paths. The
  /// shared `bootstrap` runs on page load. `entry.launcher` and `entry.image` start together at the
  /// first trigger across all hosts. The application fetches its own named dependencies.
  /// `activationBytes` excludes the bootstrap and is zero for embedded output, whose resource paths
  /// identify payloads inside the HTML. Shared paths can occur in several entries.
  public record Bundle(
      @Nullable String page,
      String entry,
      Map<String, String> resources,
      long activationBytes,
      List<WasmActivation> triggers) {
    public Bundle {
      resources = Collections.unmodifiableMap(new LinkedHashMap<>(resources));
      triggers = List.copyOf(triggers);
    }
  }
}
