package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.process.ProjectRun;
import dev.nthings.tessera.cli.process.Scratch;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.cli.publication.Publications;
import dev.nthings.tessera.cli.publication.Publications.Snapshot;
import dev.nthings.tessera.cli.publication.SiteArchive;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.CompiledSite;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.aesh.command.CommandDefinition;
import org.aesh.command.option.Option;
import org.jspecify.annotations.Nullable;

@CommandDefinition(
    name = "serve",
    description = "Preview a trusted site on loopback and rebuild on edits")
@Reference.Effects({
  "skip-project-with-snapshot",
  "listen-loopback",
  "watch-by-default",
  "stream-events"
})
public final class Serve extends ProjectCommands {
  @Option(
      name = "port",
      defaultValue = "8080",
      description = "Loopback port, defaults to 8080. Use 0 for an available port")
  private int port = 8080;

  @Option(
      name = "watch",
      description = "Source directory relative to the project, defaults to the module's src/main",
      exclusiveWith = {"no-watch", "reuse"})
  private String watch = "";

  @Option(
      name = "no-watch",
      hasValue = false,
      description = "Keep a fixed snapshot without live reload")
  private boolean fixed;

  @Option(
      name = "snapshot",
      exclusiveWith = {"resolve", "reuse", "watch"},
      description =
          "Serve one publication ID from prepare. Skip compilation, project code and watching.")
  private String id = "";

  private record Started(
      String event, String url, int port, List<String> watching, @Nullable Snapshot snapshot) {}

  @Override
  Reply execute(ProjectRun site) throws InterruptedException {
    boolean live = id.isEmpty() && !fixed && !site.reuse();
    var events = Tessera.EVENTS.get();
    if (port < 0 || port > 65535) {
      return Reply.usage("Choose a port between 0 and 65535.");
    }
    Path source =
        watch.isEmpty()
            ? site.module().resolve("src/main")
            : site.project().root().resolve(watch).normalize();
    if (live
        && (!Files.isDirectory(source)
            || site.module().resolve("target").startsWith(source)
            || source.startsWith(site.module().resolve("target")))) {
      return Reply.usage(
          "Use --watch with a source directory outside the build outputs, or --no-watch.");
    }
    var warnings = new AtomicReference<List<Diagnostic>>(List.of());
    Snapshot prepared = null;
    Supplier<CompiledSite> snapshot;
    if (id.isEmpty()) {
      snapshot =
          () -> {
            var compiled = build(site);
            warnings.set(compiled.warnings());
            return compiled;
          };
    } else {
      try {
        var publication = Publications.load(site.project(), id, "");
        warnings.set(publication.site().warnings());
        prepared = publication.snapshot();
        snapshot = publication::site;
      } catch (IOException | RuntimeException missing) {
        return Publications.unavailable(site.project(), id);
      }
    }
    try (var server =
        !live
            ? SitePreviewServer.start(snapshot.get(), port)
            : SitePreviewServer.watch(
                port,
                snapshot,
                () ->
                    events.accept(
                        Reply.ok(java.util.Map.of("event", "reloaded"), "Reloaded the preview")
                            .withDiagnostics(warnings.get())),
                error -> events.accept(failed(error)),
                source)) {
      var started =
          new Started(
              "ready",
              server.baseUrl(),
              server.port(),
              live ? List.of(source.toString()) : List.of(),
              prepared);
      events.accept(
          Reply.ok(
                  started,
                  (prepared == null ? "" : prepared.describe() + "\n")
                      + "Serving "
                      + started.url()
                      + " (Ctrl+C to stop)")
              .withDiagnostics(warnings.get()));
      new CountDownLatch(1).await();
      return Reply.text("Stopped");
    } catch (BuildFailure failure) {
      return failure.reply;
    } catch (UncheckedIOException failure) {
      return Reply.fail(4, "preview.start", failure.getMessage(), List.of());
    }
  }

  private static Reply failed(Throwable failure) {
    String message = "Keeping the last good site. ";
    if (failure instanceof BuildFailure build) {
      return build.reply.explainFailure(message);
    }
    return Reply.fail(4, "preview.rebuild", message + failure, List.of());
  }

  private static CompiledSite build(ProjectRun site) {
    try (var work = Scratch.create("tessera-preview-")) {
      var path = work.resolve("site.bin");
      var reply = site.invoke(new Request.Preview(path.toString()));
      if (reply.exit() != 0) {
        throw new BuildFailure(reply);
      }
      return SiteArchive.read(path);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Preview interrupted", interrupted);
    }
  }

  private static final class BuildFailure extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient Reply reply;

    BuildFailure(Reply reply) {
      super(reply.text());
      this.reply = reply;
    }
  }
}
