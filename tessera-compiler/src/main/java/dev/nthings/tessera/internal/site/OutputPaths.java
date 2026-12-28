package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.site.SiteRoute;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Every URL path one compilation publishes or serves, checked as it is claimed. Two claims on one
/// path collide, and a written file must not sit where another written file needs a directory.
public final class OutputPaths {

  /// What takes a path: a page, a file `written` to the output, or a handler of the host. The file
  /// that marks a directory as written by the site writer.
  public static final String PUBLICATION_MARKER = ".tessera-site";

  private record Claim(String label, @Nullable SiteRoute route, boolean written) {
    boolean host() {
      return !written && route == null;
    }

    Location location() {
      return route == null
          ? Location.ROOT
          : new Location(route.path().value(), route.document().title(), List.of(), "", null, null);
    }
  }

  private final Map<String, Claim> claims = new LinkedHashMap<>();
  private final Set<String> directories = new HashSet<>();
  private final SequencedMap<String, Asset> files = new LinkedHashMap<>();
  private final List<Diagnostic> diagnostics;

  /// Reports into `diagnostics`.
  OutputPaths(List<Diagnostic> diagnostics) {
    this.diagnostics = Objects.requireNonNull(diagnostics);
  }

  /// Claims the route path, the document URL and the output file of `route`.
  void page(SiteRoute route) {
    var path = route.path().value();
    var output = route.address().outputPath().value();
    var claim = new Claim("Route \"" + path + "\"", route, output.equals(path));
    if (!claim(path, claim)) {
      return;
    }
    var document = Objects.requireNonNull(route.documentUri().getPath());
    if (!document.equals(path)) {
      claim(document, claim);
    }
    if (!claim.written()) {
      claim(output, new Claim("Route \"" + path + "\" output " + output, route, true));
    }
  }

  /// Claims `file`, described as `kind` such as "File".
  void file(Asset file, String kind) {
    var path = file.path().value();
    files.putIfAbsent(path, file);
    reserve(path, kind);
  }

  /// Claims a generated resource, which pages may share: the same file again is published once.
  void generated(Asset file) {
    if (!file.equals(files.get(file.path().value()))) {
      file(file, "Generated file");
    }
  }

  /// Claims `path` for a file the compilation writes later.
  void reserve(String path, String kind) {
    claim(path, new Claim(kind + " \"" + path + "\"", null, true));
  }

  /// Claims `path` for a `kind` of host handler, such as "Redirect".
  void host(String path, String kind) {
    claim(path, new Claim(kind + " \"" + path + "\"", null, false));
  }

  /// The route whose page answers `path` exactly, or null.
  @Nullable SiteRoute route(String path) {
    var claim = claims.get(path);
    return claim == null ? null : claim.route();
  }

  /// Every claimed path.
  Set<String> claimed() {
    return Collections.unmodifiableSet(claims.keySet());
  }

  /// The claimed files with content, in claim order. The compilation adds the files it reserved.
  SequencedMap<String, Asset> files() {
    return files;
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
    // The writer owns this path. It is not a published URL that links may target.
    var marker = "/" + PUBLICATION_MARKER;
    if (path.equals(marker) || path.startsWith(marker + "/")) {
      report(claim, claim.label() + " conflicts with the publication marker " + marker);
      return false;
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
    parents.forEach(parent -> directories.add(parent.value()));
    return true;
  }

  private void report(String path, Claim claim, Claim existing) {
    var route = claim.route();
    var other = existing.route();
    if (route != null && other != null && route.path().equals(other.path())) {
      diagnostics.add(
          new Diagnostic(
              "duplicate-route",
              "Route path \"" + route.path() + "\" is declared more than once",
              "Give each route a distinct path, or remove the duplicate route.",
              claim.location(),
              existing.location()));
      return;
    }
    diagnostics.add(
        new Diagnostic(
            claim.host() || existing.host() ? "host-route-conflict" : "file-path-collision",
            claim.label() + " takes " + path + " from " + existing.label(),
            "Give each page, file, endpoint and redirect its own path.",
            route != null ? claim.location() : existing.location(),
            null));
  }

  private void report(Claim claim, String message) {
    diagnostics.add(
        new Diagnostic(
            "file-path-collision",
            message,
            "Move one of these outputs to another path.",
            claim.location(),
            null));
  }
}
