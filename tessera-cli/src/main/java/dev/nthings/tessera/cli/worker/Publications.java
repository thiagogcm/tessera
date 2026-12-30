package dev.nthings.tessera.cli.worker;

import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.cli.reply.Reply;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.site.CompiledSite;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/// Prepared publications belong to one target. Readers always name the complete artifact. The last
/// successful ID is a recovery hint only, never an implicit choice for inspection.
public final class Publications {
  private Publications() {}

  public record Build(
      Packaged.Build cli, String target, String site, boolean sources, boolean sourceProfile) {}

  public record Snapshot(String id, Build build) {
    public String describe() {
      return "Snapshot "
          + id
          + (build.sources()
              ? build.sourceProfile() ? " (inspection)" : " (inspection with release classpath)"
              : " (release, authoring locations and style history unavailable)");
    }
  }

  private record Prepared(Snapshot snapshot, List<String> routes) {}

  private static Path directory(Path root, String target) {
    // A build must only advertise a last good publication it can replay.
    return root.resolve("target/tessera-snapshots")
        .resolve(Packaged.BUILD.version() + "-" + Packaged.BUILD.revision())
        .resolve(target.isEmpty() ? "_default" : target);
  }

  private static String mode(boolean sources) {
    return sources ? "inspection" : "release";
  }

  static Reply prepare(String target, SiteProject project, boolean sources) {
    var root = Path.of("").toAbsolutePath();
    var directory = directory(root, target);
    var build =
        new Build(
            Packaged.BUILD,
            target,
            project.getClass().getName(),
            sources,
            Boolean.getBoolean("tessera.sources"));
    CompiledSite site;
    Map<String, StyleReport> reports;
    if (sources) {
      var publication = Inspector.of(project.compiler()).site(project::definition);
      site = publication.site();
      reports = publication.styles();
    } else {
      site = project.compiler().withSources(false).compile(project.definition());
      reports = Map.of();
    }
    try {
      Files.createDirectories(directory);
      var temporary = Files.createTempFile(directory, "preparing-", ".tmp");
      try {
        PreviewSnapshot.write(
            temporary, site, build, sources ? ProjectSources.capture() : Map.of(), reports);
        var id = mode(sources) + "-" + digest(temporary);
        publish(temporary, directory.resolve(id));
        var current = Files.createTempFile(directory, "current-", ".tmp");
        try {
          Files.writeString(current, id);
          publish(current, directory.resolve(mode(sources)));
        } finally {
          Files.deleteIfExists(current);
        }
        var snapshot = new Snapshot(id, build);
        var routes =
            site.pages().keySet().stream()
                .map(r -> PageAddress.of(r).documentUri().toString())
                .toList();
        var result =
            Reply.ok(
                    new Prepared(snapshot, routes),
                    snapshot.describe() + "\n" + String.join("\n", routes))
                .withDiagnostics(site.warnings());
        if (routes.isEmpty()) {
          return result;
        }
        var command =
            new ArrayList<>(
                Reply.command("inspect", routes.getFirst(), "--accessibility", "--snapshot", id));
        command.addAll(projectOptions(root, target));
        return result.then(List.copyOf(command));
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException | UncheckedIOException failure) {
      return Reply.fail(4, "snapshot.write", failure.toString(), List.of());
    }
  }

  private static List<String> projectOptions(Path root, String target) {
    return target.isEmpty()
        ? List.of("--project", root.toString())
        : List.of("--project", root.toString(), "--target", target);
  }

  private static void publish(Path temporary, Path destination) throws IOException {
    Files.move(
        temporary,
        destination,
        StandardCopyOption.ATOMIC_MOVE,
        StandardCopyOption.REPLACE_EXISTING);
  }

  public static Optional<String> lastGood(Path root, String target, boolean sources) {
    var dir = directory(root, target);
    try {
      var id = Files.readString(dir.resolve(mode(sources)));
      return valid(id) && id.startsWith(mode(sources) + "-") && id.endsWith(digest(dir.resolve(id)))
          ? Optional.of(id)
          : Optional.empty();
    } catch (IOException unavailable) {
      return Optional.empty();
    }
  }

  private static boolean valid(String id) {
    return id.matches("(inspection|release)-[a-f0-9]{64}");
  }

  private static String digest(Path file) throws IOException {
    try (var in = Files.newInputStream(file);
        var out =
            new DigestOutputStream(
                OutputStream.nullOutputStream(), MessageDigest.getInstance("SHA-256"))) {
      in.transferTo(out);
      return HexFormat.of().formatHex(out.getMessageDigest().digest());
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  public static Reply unavailable(Path root, String target, String id) {
    var command = new ArrayList<>(Reply.command("prepare"));
    command.addAll(projectOptions(root, target));
    if (id.startsWith("release-")) {
      command.add("--release");
    }
    return Reply.fail(
        3,
        "snapshot.unavailable",
        "Snapshot " + id + " is missing, damaged or incompatible. Prepare this target again.",
        List.of(List.copyOf(command)));
  }

  public record Preview(CompiledSite site, Snapshot snapshot) {}

  public static Preview preview(Path root, String target, String id) throws IOException {
    var content = load(root, target, id, "");
    return new Preview(
        content.site(), new Snapshot(id, Objects.requireNonNull(content.publication())));
  }

  private static PreviewSnapshot.Contents load(Path root, String target, String id, String route)
      throws IOException {
    if (!valid(id)) {
      throw new IOException("Invalid publication ID");
    }
    var path = directory(root, target).resolve(id);
    if (!id.endsWith(digest(path))) {
      throw new IOException("Publication changed");
    }
    var content = PreviewSnapshot.read(path, route);
    var build = content.publication();
    if (build == null
        || !build.target().equals(target)
        || !build.cli().equals(Packaged.BUILD)
        || !id.startsWith(mode(build.sources()) + "-")) {
      throw new IOException("Incompatible publication");
    }
    return content;
  }

  static Reply inspect(String target, Request.Replay replay) {
    var root = Path.of("").toAbsolutePath();
    var request = replay.measure();
    var address = PageAddress.of(request.route());
    var path = address.routePath();
    PreviewSnapshot.Contents content;
    try {
      content = load(root, target, replay.id(), path);
    } catch (IOException | RuntimeException unavailable) {
      return unavailable(root, target, replay.id());
    }
    if (!content.site().pages().containsKey(path)) {
      return Reply.fail(
          3,
          "route.notFound",
          "No route "
              + path
              + " in snapshot "
              + replay.id()
              + ". Routes: "
              + String.join(", ", content.site().pages().keySet()),
          List.of());
    }
    var snapshot = new Snapshot(replay.id(), Objects.requireNonNull(content.publication()));
    var input = new BrowserInspection.Input(target, snapshot, content.paths());
    var report = content.styles();
    if (report == null) {
      report = new StyleReport("", List.of(), List.of());
    }
    return BrowserInspection.inspect(
            request, address.documentUri().toString(), content.site(), report, input)
        .withDiagnostics(content.site().warnings())
        .explainFailure(snapshot.describe() + ". ");
  }
}
