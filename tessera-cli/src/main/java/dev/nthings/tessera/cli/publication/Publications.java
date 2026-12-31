package dev.nthings.tessera.cli.publication;

import dev.nthings.tessera.cli.protocol.Exchange;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.page.PublicationSizes;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.CompiledSite;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    public Snapshot(String id, Build build) {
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

  /// A saved publication, with its Java source paths and the declaration report of one route.
  public record Publication(
      Snapshot snapshot,
      CompiledSite site,
      Map<String, String> paths,
      @Nullable StyleReport styles) {}

  private record Compiled(
      CompiledSite site, Map<String, StyleReport> reports, @Nullable PublicationSizes sizes) {
    static Compiled compile(SiteProject project, Request.Publish request) {
      if (request.sources()) {
        var inspector = Inspector.of(project.compiler());
        var measured = request.sizes() ? inspector.siteWithSizes(project::definition) : null;
        var output = measured == null ? inspector.site(project::definition) : measured.output();
        return new Compiled(
            output.site(), output.styles(), measured == null ? null : measured.sizes());
      }
      var compiler = project.compiler().withSources(false);
      var definition = project.definition();
      if (request.sizes()) {
        var measured = compiler.compileWithSizes(definition);
        return new Compiled(measured.output(), Map.of(), measured.sizes());
      }
      return new Compiled(compiler.compile(definition), Map.of(), null);
    }
  }

  private static Path directory(Project project) {
    var target = project.target();
    // A build must only advertise a last good publication it can replay.
    return project
        .root()
        .resolve("target/tessera-snapshots")
        .resolve(Packaged.BUILD.version() + "-" + Packaged.BUILD.revision())
        .resolve(target.isEmpty() ? "_default" : target);
  }

  private static String mode(boolean sources) {
    return sources ? "inspection" : "release";
  }

  public static Reply publish(
      Project project, SiteProject definition, Request.Publish request, Exchange exchange) {
    var root = project.root();
    var directory = directory(project);
    var sources = request.sources();
    var compiled = Compiled.compile(definition, request);
    var site = compiled.site();
    var output = request.output().isEmpty() ? null : root.resolve(request.output()).normalize();
    try {
      var inputs = ProjectInputs.read(exchange.folder());
      var build =
          new Build(
              Packaged.BUILD,
              project.target(),
              definition.getClass().getName(),
              sources,
              inputs.sourceProfile(),
              inputs.fingerprint(),
              exchange.imageDecisions());
      Files.createDirectories(directory);
      var temporary = Files.createTempFile(directory, "preparing-", ".tmp");
      try {
        var digest = ProjectInputs.sha256();
        try (var out = new DigestOutputStream(Files.newOutputStream(temporary), digest)) {
          SiteArchive.write(
              out,
              site,
              build,
              sources ? ProjectSources.capture(root, inputs.entries()) : Map.of(),
              compiled.reports());
        }
        var id = mode(sources) + "-" + HexFormat.of().formatHex(digest.digest());
        if (!inputs.unchanged(root)) {
          return ProjectInputs.changed(project, request);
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
        return result(project, new Snapshot(id, build), compiled, output);
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException | UncheckedIOException failure) {
      return Reply.fail(4, "snapshot.write", failure.toString(), List.of());
    }
  }

  private static Reply result(
      Project project, Snapshot snapshot, Compiled compiled, @Nullable Path output) {
    var site = compiled.site();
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
      var sizes = compiled.sizes();
      if (sizes != null) {
        data.put("sizes", sizes);
        text += "\n" + sizes.toText();
      }
    }
    var result = Reply.ok(data, text).withDiagnostics(site.warnings());
    if (routes.isEmpty()) {
      return result;
    }
    return result.then(
        project.command(
            "inspect", routes.getFirst(), "--accessibility", "--snapshot", snapshot.id()));
  }

  private static void publish(Path temporary, Path destination) throws IOException {
    Files.move(
        temporary,
        destination,
        StandardCopyOption.ATOMIC_MOVE,
        StandardCopyOption.REPLACE_EXISTING);
  }

  public static Optional<String> lastGood(Project project, boolean sources) {
    try {
      var id = Files.readString(directory(project).resolve(mode(sources)));
      if (!id.startsWith(mode(sources) + "-")) {
        return Optional.empty();
      }
      bytes(project, id);
      return Optional.of(id);
    } catch (IOException unavailable) {
      return Optional.empty();
    }
  }

  public static Reply unavailable(Project project, String id) {
    return Reply.fail(
        3,
        "snapshot.unavailable",
        "Snapshot " + id + " is missing, damaged or incompatible. Prepare this target again.",
        List.of(
            id.startsWith("release-")
                ? project.command("prepare", "--release")
                : project.command("prepare")));
  }

  // The bytes that match the ID are the bytes that get parsed.
  private static byte[] bytes(Project project, String id) throws IOException {
    if (!id.matches("(inspection|release)-[a-f0-9]{64}")) {
      throw new IOException("Invalid publication ID");
    }
    var bytes = Files.readAllBytes(directory(project).resolve(id));
    if (!id.endsWith(HexFormat.of().formatHex(ProjectInputs.sha256().digest(bytes)))) {
      throw new IOException("Publication changed");
    }
    return bytes;
  }

  /// Reads one publication with the declaration report of `route`, or no report when it is empty.
  public static Publication load(Project project, String id, String route) throws IOException {
    var content = SiteArchive.read(new ByteArrayInputStream(bytes(project, id)), route);
    var build = content.publication();
    if (build == null
        || !build.target().equals(project.target())
        || !build.cli().equals(Packaged.BUILD)
        || !id.startsWith(mode(build.sources()) + "-")) {
      throw new IOException("Incompatible publication");
    }
    return new Publication(
        new Snapshot(id, build), content.site(), content.paths(), content.styles());
  }
}
