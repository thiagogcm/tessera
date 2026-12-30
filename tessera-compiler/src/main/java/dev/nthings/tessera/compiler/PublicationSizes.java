package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.WasmActivation;
import java.util.List;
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
        out.append(bundle.triggers().stream().map(Enum::name).collect(Collectors.joining(" or ")))
            .append("\n    bootstrap on load  ")
            .append(bundle.bootstrap())
            .append("\n    launcher  ")
            .append(bundle.launcher())
            .append("\n    image  ")
            .append(bundle.image());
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

  /// One bundle on one page (null for a standalone document). The bootstrap runs on page load. The
  /// launcher and image start together at the first of the listed triggers across all hosts. An
  /// immediate host makes `LOAD` the only trigger. In inline mode the paths identify embedded
  /// resources already delivered with the document.
  public record Bundle(
      @Nullable String page,
      String bootstrap,
      String launcher,
      String image,
      List<WasmActivation> triggers) {
    public Bundle {
      triggers = List.copyOf(triggers);
    }
  }
}
