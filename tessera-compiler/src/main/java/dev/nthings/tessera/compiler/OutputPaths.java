package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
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
/// Standalone pages and whole sites share it.
final class OutputPaths {

  /// What answers a claimed path.
  enum Kind {
    /// A page, at its route path, its document URL and its output file.
    PAGE,
    /// A file written to the output, registered now or generated later.
    FILE,
    /// A path the host application serves.
    ENDPOINT,
    /// A path the host redirects.
    REDIRECT
  }

  private record Claim(
      Kind kind, String label, @Nullable Asset file, @Nullable SiteRoute route, boolean written) {
    Location location() {
      return route == null
          ? Location.ROOT
          : CompilationState.siteLocation(route.path().value(), route.document().title());
    }
  }

  private final Map<String, Claim> claims = new LinkedHashMap<>();
  private final Set<String> writtenFiles = new HashSet<>();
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
    var output = SiteRoute.outputUrlPathFor(path);
    var claim = new Claim(Kind.PAGE, "Route \"" + path + "\"", null, route, output.equals(path));
    if (!claim(path, claim)) {
      return;
    }
    var document = Objects.requireNonNull(route.documentUri().getPath());
    if (!document.equals(path)) {
      claim(document, claim);
    }
    if (!claim.written()) {
      claim(
          output,
          new Claim(Kind.PAGE, "Route \"" + path + "\" output " + output, null, route, true));
    }
  }

  /// Claims `file`, described as `kind` such as "File".
  void file(Asset file, String kind) {
    var path = file.path().value();
    if (claim(path, new Claim(Kind.FILE, kind + " \"" + path + "\"", file, null, true))) {
      files.put(path, file);
    }
  }

  /// Claims a generated resource, which pages may share: the same file again is published once.
  void generated(Asset file) {
    var existing = claims.get(file.path().value());
    if (existing == null || !file.equals(existing.file())) {
      file(file, "Generated file");
    }
  }

  /// Claims `path` for a file the compilation writes later.
  void reserve(String path, String kind) {
    claim(path, new Claim(Kind.FILE, kind + " \"" + path + "\"", null, null, true));
  }

  /// Claims `path` for the host: an application endpoint or a redirect source.
  void host(OutputPath path, Kind kind) {
    var label = (kind == Kind.ENDPOINT ? "Dynamic route" : "Redirect") + " \"" + path + "\"";
    claim(path.value(), new Claim(kind, label, null, null, false));
  }

  /// What answers `path` exactly, or null.
  @Nullable Kind kind(String path) {
    var claim = claims.get(path);
    return claim == null ? null : claim.kind();
  }

  /// Every claimed path.
  Set<String> claimed() {
    return Collections.unmodifiableSet(claims.keySet());
  }

  /// The claimed files with content, in claim order.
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
    if (directories.contains(path)) {
      report(claim, claim.label() + " is written where other outputs need the directory " + path);
      return false;
    }
    for (var parent : OutputPath.of(path).parents()) {
      if (writtenFiles.contains(parent.value())) {
        report(claim, claim.label() + " needs the directory " + parent + ", which is a file");
        return false;
      }
    }
    writtenFiles.add(path);
    OutputPath.of(path).parents().forEach(parent -> directories.add(parent.value()));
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
              claim.location()));
      return;
    }
    var host =
        claim.kind() == Kind.ENDPOINT
            || claim.kind() == Kind.REDIRECT
            || existing.kind() == Kind.ENDPOINT
            || existing.kind() == Kind.REDIRECT;
    diagnostics.add(
        new Diagnostic(
            host ? "host-route-conflict" : "file-path-collision",
            claim.label() + " takes " + path + " from " + existing.label(),
            "Give each page, file, endpoint and redirect its own path.",
            route != null ? claim.location() : existing.location()));
  }

  private void report(Claim claim, String message) {
    diagnostics.add(
        new Diagnostic(
            "file-path-collision",
            message,
            "Move one of these outputs to another path.",
            claim.location()));
  }
}
