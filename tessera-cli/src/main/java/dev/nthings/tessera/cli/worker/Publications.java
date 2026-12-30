package dev.nthings.tessera.cli.worker;

import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.cli.reply.Reply;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.compiler.PublicationSizes;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.CompiledSite;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/// Prepared publications belong to one target. Readers always name the complete artifact. The last
/// successful ID is a recovery hint only, never an implicit choice for inspection.
public final class Publications {
  private Publications() {}

  public record Build(
      Packaged.Build cli,
      String target,
      String site,
      boolean sources,
      boolean sourceProfile,
      String runtimeSha256,
      List<Reply.Image> images) {}

  public record Snapshot(String id, Build build, String mode, @Nullable String authoringNote) {
    Snapshot(String id, Build build) {
      this(id, build, Publications.mode(build.sources()), note(build));
    }

    private static @Nullable String note(Build build) {
      if (!build.sources()) {
        return "Release output omits authoring locations and style history. Run prepare for source evidence.";
      }
      return build.sourceProfile()
          ? null
          : "The release classpath omits live image origins. Run prepare without --reuse to rebuild for inspection.";
    }

    public String describe() {
      return "Snapshot "
          + id
          + " ("
          + mode
          + ")"
          + (authoringNote == null ? "" : " " + authoringNote);
    }
  }

  private record Publication(
      CompiledSite site, Map<String, StyleReport> reports, @Nullable PublicationSizes sizes) {
    static Publication compile(SiteProject project, Request.Publish request) {
      if (request.sources()) {
        var inspector = Inspector.of(project.compiler());
        var measured = request.sizes() ? inspector.siteWithSizes(project::definition) : null;
        var output = measured == null ? inspector.site(project::definition) : measured.output();
        return new Publication(
            output.site(), output.styles(), measured == null ? null : measured.sizes());
      }
      var compiler = project.compiler().withSources(false);
      var definition = project.definition();
      if (request.sizes()) {
        var measured = compiler.compileWithSizes(definition);
        return new Publication(measured.output(), Map.of(), measured.sizes());
      }
      return new Publication(compiler.compile(definition), Map.of(), null);
    }
  }

  private static Path directory(Path root, String target) {
    // A build must only advertise a last good publication it can replay.
    return root.resolve("target/tessera-snapshots")
        .resolve(Packaged.BUILD.version() + "-" + Packaged.BUILD.revision())
        .resolve(target.isEmpty() ? "_default" : target);
  }

  private static String mode(boolean sources) {
    return sources ? "inspection" : "release";
  }

  static Reply publish(String target, SiteProject project, Request.Publish request, Path work) {
    var root = Path.of("").toAbsolutePath();
    var directory = directory(root, target);
    var sources = request.sources();
    var publication = Publication.compile(project, request);
    var site = publication.site();
    var output = request.output().isEmpty() ? null : root.resolve(request.output()).normalize();
    try {
      var inputs = ProjectInputs.read(work);
      var build =
          new Build(
              Packaged.BUILD,
              target,
              project.getClass().getName(),
              sources,
              inputs.sourceProfile(),
              inputs.fingerprint(),
              Reply.imageDecisions(Files.readAllLines(work.resolve("images.log"))));
      Files.createDirectories(directory);
      var temporary = Files.createTempFile(directory, "preparing-", ".tmp");
      try {
        var digest = ProjectInputs.sha256();
        try (var out = new DigestOutputStream(Files.newOutputStream(temporary), digest)) {
          PreviewSnapshot.write(
              out,
              site,
              build,
              sources ? ProjectSources.capture(inputs.entries()) : Map.of(),
              publication.reports());
        }
        var id = mode(sources) + "-" + HexFormat.of().formatHex(digest.digest());
        if (!inputs.unchanged(root)) {
          return ProjectInputs.changed(root, target, request);
        }
        var current = Files.createTempFile(directory, "current-", ".tmp");
        try {
          Files.writeString(current, id);
          if (output != null) {
            try {
              SiteWriter.writeToDirectory(site, output);
            } catch (IllegalArgumentException | UncheckedIOException failure) {
              return Reply.fail(4, "site.publish", failure.getMessage(), List.of())
                  .withDiagnostics(site.warnings());
            }
          }
          publish(temporary, directory.resolve(id));
          publish(current, directory.resolve(mode(sources)));
        } finally {
          Files.deleteIfExists(current);
        }
        return result(root, new Snapshot(id, build), publication, output);
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException | UncheckedIOException failure) {
      return Reply.fail(4, "snapshot.write", failure.toString(), List.of());
    }
  }

  private static Reply result(
      Path root, Snapshot snapshot, Publication publication, @Nullable Path output) {
    var site = publication.site();
    var routes =
        site.pages().keySet().stream()
            .map(r -> PageAddress.of(r).documentUri().toString())
            .toList();
    var data = new LinkedHashMap<String, Object>();
    data.put("snapshot", snapshot);
    var text = snapshot.describe();
    if (output == null) {
      data.put("routes", routes);
      text += "\n" + String.join("\n", routes);
    } else {
      int pages = site.pages().size();
      int assets = site.assets().size();
      data.put("output", output.toString());
      data.put("pages", pages);
      data.put("assets", assets);
      text = "Published " + pages + " pages and " + assets + " assets to " + output + "\n" + text;
      var sizes = publication.sizes();
      if (sizes != null) {
        data.put("sizes", sizes);
        text += "\n" + sizes.toText();
      }
    }
    var result = Reply.ok(data, text).withDiagnostics(site.warnings());
    if (routes.isEmpty()) {
      return result;
    }
    var command =
        new ArrayList<>(
            Reply.command(
                "inspect", routes.getFirst(), "--accessibility", "--snapshot", snapshot.id()));
    command.addAll(projectOptions(root, snapshot.build().target()));
    return result.then(List.copyOf(command));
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
        var out = new DigestOutputStream(OutputStream.nullOutputStream(), ProjectInputs.sha256())) {
      in.transferTo(out);
      return HexFormat.of().formatHex(out.getMessageDigest().digest());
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

  static PreviewSnapshot.Contents load(Path root, String target, String id, String route)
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
