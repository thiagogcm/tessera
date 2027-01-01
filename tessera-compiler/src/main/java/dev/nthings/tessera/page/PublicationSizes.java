package dev.nthings.tessera.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.internal.foundation.Utf8;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// The bytes one compiled page or site publishes, from [CompiledPage#sizes()] or
/// [CompiledSite#sizes()][dev.nthings.tessera.site.CompiledSite#sizes()]. [#files()] lists every
/// output largest first, with ties ordered by path. [#totalBytes()] is the sum of the UTF-8 HTML
/// and all external files, including deployment metadata. A shared path counts once. Two paths with
/// identical content count twice.
///
/// [#embedded()] explains bytes already in the HTML, largest first. [#bundles()] describes when
/// browser applications can start, and [#workers()] the files behind each dedicated worker, which
/// [#files()] already counts. Measure actual network transfer in a browser.
public record PublicationSizes(
    long htmlBytes,
    long externalBytes,
    long totalBytes,
    List<File> files,
    List<EmbeddedResource> embedded,
    List<PublishedBundle> bundles,
    List<PublishedWorker> workers) {
  public PublicationSizes {
    files = List.copyOf(files);
    embedded = List.copyOf(embedded);
    bundles = List.copyOf(bundles);
    workers = List.copyOf(workers);
  }

  /// The report of `files`, whose HTML already holds the `embedded` payloads.
  public static PublicationSizes of(
      Collection<File> files,
      Collection<EmbeddedResource> embedded,
      Collection<PublishedBundle> bundles,
      Collection<PublishedWorker> workers) {
    var html = files.stream().filter(File::html).mapToLong(File::bytes).sum();
    var total = files.stream().mapToLong(File::bytes).sum();
    return new PublicationSizes(
        html,
        total - html,
        total,
        files.stream()
            .sorted(
                Comparator.comparingLong(File::bytes)
                    .reversed()
                    .thenComparing(file -> Objects.requireNonNullElse(file.path(), "")))
            .toList(),
        embedded.stream()
            .sorted(Comparator.comparingLong(EmbeddedResource::bytes).reversed())
            .toList(),
        List.copyOf(bundles),
        List.copyOf(workers));
  }

  /// The totals, files, embedded payloads, activation hints and worker files in plain text.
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
    if (!workers.isEmpty()) {
      out.append("\nWorker files");
      for (var worker : workers) {
        out.append("\n  ");
        if (worker.page() != null) {
          out.append(worker.page()).append("  ");
        }
        out.append(worker.name()).append("  ").append(worker.bytes()).append(" bytes");
        worker
            .resources()
            .forEach((id, path) -> out.append("\n    ").append(id).append("  ").append(path));
      }
    }
    return out.toString();
  }

  /// One emitted file. The path is root-relative, or null for a standalone HTML document whose
  /// destination the caller chooses.
  public record File(@Nullable String path, long bytes, boolean html) {

    /// The document `html`, written to `path`.
    public static File page(@Nullable String path, String html) {
      return new File(path, Utf8.length(html), true);
    }

    /// The published file `asset`.
    public static File asset(Asset asset) {
      return new File(asset.path().value(), asset.byteLength(), false);
    }
  }
}
