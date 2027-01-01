package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Every URL path one compilation publishes or serves, checked as it is claimed. Two claims on one
/// path collide, and a written file must not sit where another written file needs a directory.
public final class OutputPaths {

  /// What takes a path: a page, a file `written` to the output, or a handler of the host.
  private record Claim(
      String label, @Nullable PageAddress page, Location location, boolean written) {
    boolean host() {
      return !written && page == null;
    }
  }

  private final Map<String, Claim> claims = new LinkedHashMap<>();
  private final Set<String> directories = new HashSet<>();

  /// The path of each written file by its lowercase form, which is all that a disk ignoring letter
  /// case, the default on macOS and Windows, tells apart.
  private final Map<String, String> written = new HashMap<>();

  private final SequencedMap<String, Asset> files = new LinkedHashMap<>();
  private final List<Diagnostic> diagnostics;

  /// Reports into `diagnostics`.
  public OutputPaths(List<Diagnostic> diagnostics) {
    this.diagnostics = Objects.requireNonNull(diagnostics);
  }

  /// Claims the route path, the document URL and the output file of the page titled `title`.
  public void page(PageAddress page, String title) {
    var path = page.routePath();
    var output = page.outputPath().value();
    var location = new Location(path, title, List.of(), "", null, null);
    var claim = new Claim("Route \"" + path + "\"", page, location, output.equals(path));
    if (!claim(path, claim)) {
      return;
    }
    var document = Objects.requireNonNull(page.documentUri().getPath());
    if (!document.equals(path)) {
      claim(document, claim);
    }
    if (!claim.written()) {
      claim(output, new Claim(claim.label() + " output " + output, page, location, true));
    }
  }

  /// Publish repeated references to the same content once. A different type or different bytes at
  /// that path still constitute a second, conflicting claim.
  public void file(Asset file, String kind) {
    var path = file.path().value();
    var published = files.putIfAbsent(path, file);
    if (!file.equals(published)) {
      reserve(path, kind);
    }
  }

  /// Claims `path` for a file whose content [#fill] adds later, or that the writer adds.
  public void reserve(String path, String kind) {
    claim(path, new Claim(kind + " \"" + path + "\"", null, Location.ROOT, true));
  }

  /// Adds the content of a reserved path.
  public void fill(Asset file) {
    var path = file.path().value();
    if (!claims.containsKey(path) || files.putIfAbsent(path, file) != null) {
      throw new IllegalStateException("Not a reserved path without content: " + path);
    }
  }

  /// Claims `path` for a `kind` of host handler, such as "Redirect".
  public void host(String path, String kind) {
    claim(path, new Claim(kind + " \"" + path + "\"", null, Location.ROOT, false));
  }

  /// The page that answers `path` exactly, or null.
  public @Nullable PageAddress page(String path) {
    var claim = claims.get(path);
    return claim == null ? null : claim.page();
  }

  /// Every claimed path.
  public Set<String> claimed() {
    return Collections.unmodifiableSet(claims.keySet());
  }

  /// The claimed files with content, in the order it was added.
  public SequencedMap<String, Asset> files() {
    return Collections.unmodifiableSequencedMap(files);
  }

  /// Takes `path` for `claim`, reporting what already holds it or the directory it needs.
  private boolean claim(String path, Claim claim) {
    var existing = claims.putIfAbsent(path, claim);
    if (existing != null) {
      report(path, claim, existing);
      return false;
    }
    if (!claim.written()) {
      return true;
    }
    if (directories.contains(path)) {
      report(claim, claim.label() + " is written where other outputs need the directory " + path);
      return false;
    }
    var parents = OutputPath.of(path).parents();
    for (var parent : parents) {
      var holder = claims.get(parent.value());
      if (holder != null && holder.written()) {
        report(claim, claim.label() + " needs the directory " + parent + ", which is a file");
        return false;
      }
    }
    var lookalike = written.putIfAbsent(path.toLowerCase(Locale.ROOT), path);
    if (lookalike != null) {
      report(
          claim,
          claim.label()
              + " differs from "
              + lookalike
              + " only in letter case, so one replaces the other on disks that ignore case");
      return false;
    }
    parents.forEach(parent -> directories.add(parent.value()));
    return true;
  }

  private void report(String path, Claim claim, Claim existing) {
    var page = claim.page();
    if (page != null && page.equals(existing.page())) {
      diagnostics.add(
          Diagnostic.error(
              "duplicate-route",
              "Route path \"" + page.routePath() + "\" is declared more than once",
              "Give each route a distinct path, or remove the duplicate route.",
              claim.location(),
              existing.location()));
      return;
    }
    diagnostics.add(
        Diagnostic.error(
            claim.host() || existing.host() ? "host-route-conflict" : "file-path-collision",
            claim.label() + " takes " + path + " from " + existing.label(),
            "Give each page, file, endpoint and redirect its own path.",
            page != null ? claim.location() : existing.location(),
            null));
  }

  private void report(Claim claim, String message) {
    diagnostics.add(
        Diagnostic.error(
            "file-path-collision",
            message,
            "Move one of these outputs to another path.",
            claim.location(),
            null));
  }
}
