package dev.nthings.tessera.compiler;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;

/// Publishes a complete site on disk. Use a dedicated directory and a single writer per site.
public final class SiteWriter {
  private SiteWriter() {}

  /// How to handle files outside the new build.
  public enum Cleanup {
    /// Remove stale output, keeping top-level dot entries such as `.git`.
    REPLACE,
    /// Also retain other files. A file/directory conflict aborts publication.
    PRESERVE
  }

  /// Publishes with [Cleanup#REPLACE].
  public static void writeToDirectory(CompiledSite site, Path outputDirectory) {
    writeToDirectory(site, outputDirectory, Cleanup.REPLACE);
  }

  /// Stages the complete tree beside the destination before replacing it. Two atomic moves are
  /// needed for an existing directory, so readers may briefly see no directory. Restores the old
  /// tree if the second move fails. Requires a filesystem supporting atomic directory moves.
  public static void writeToDirectory(CompiledSite site, Path outputDirectory, Cleanup cleanup) {
    Objects.requireNonNull(cleanup);
    var root = outputDirectory.toAbsolutePath().normalize();
    try {
      checkCleanable(root);
      var parent = Files.createDirectories(Objects.requireNonNull(root.getParent())).toRealPath();
      var target = parent.resolve(Objects.requireNonNull(root.getFileName()));
      checkCleanable(target);
      var existing = Files.exists(target, LinkOption.NOFOLLOW_LINKS);
      if (existing && !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
        throw new IllegalArgumentException("Expected a real output directory: " + target);
      }
      var work = Files.createTempDirectory(parent, ".tessera-");
      var backup = work.resolve("previous");
      try {
        var staged = Files.createDirectory(work.resolve("site"));
        writeSite(site, staged);
        if (existing) {
          preserve(target, staged, cleanup);
          Files.move(target, backup, StandardCopyOption.ATOMIC_MOVE);
        }
        try {
          Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
          if (existing) {
            try {
              Files.move(backup, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException restore) {
              failure.addSuppressed(restore);
              throw new IOException("Previous site retained at " + backup, failure);
            }
          }
          throw failure;
        }
        if (existing) {
          deleteTree(backup);
        }
      } finally {
        // Never discard the recovery copy after a failed rollback.
        if (Files.notExists(backup, LinkOption.NOFOLLOW_LINKS)) {
          deleteTree(work);
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void checkCleanable(Path root) throws IOException {
    var home = Path.of(System.getProperty("user.home", "/")).toAbsolutePath().normalize();
    var working = Path.of("").toRealPath();
    if (root.getParent() == null || home.startsWith(root) || working.startsWith(root)) {
      throw new IllegalArgumentException(
          "Refusing to replace " + root + ": choose a dedicated output directory");
    }
  }

  private static void writeSite(CompiledSite site, Path root) throws IOException {
    for (var entry : site.pages().entrySet()) {
      writeFile(
          root,
          SiteRoute.outputPathFor(entry.getKey()),
          entry.getValue().getBytes(StandardCharsets.UTF_8));
    }
    var notFound = site.notFoundPage();
    if (notFound != null) {
      writeFile(
          root,
          Path.of(SiteArtifacts.NOT_FOUND_PATH.substring(1)),
          notFound.getBytes(StandardCharsets.UTF_8));
    }
    for (var file : site.assets().values()) {
      writeFile(root, file.relativeOutputPath(), file.contentView());
    }
  }

  private static void writeFile(Path root, Path relative, byte[] content) throws IOException {
    var target = root.resolve(relative).normalize();
    if (!target.startsWith(root)) {
      throw new IllegalArgumentException("Output escapes the site directory: " + relative);
    }
    Files.createDirectories(Objects.requireNonNull(target.getParent()));
    Files.write(target, content, StandardOpenOption.CREATE_NEW);
  }

  private static void preserve(Path root, Path staged, Cleanup cleanup) throws IOException {
    Files.walkFileTree(
        root,
        new SimpleFileVisitor<>() {
          private boolean keep(Path path) {
            return cleanup == Cleanup.PRESERVE
                || root.relativize(path).getName(0).toString().startsWith(".");
          }

          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
              throws IOException {
            if (!dir.equals(root)) {
              if (!keep(dir)) {
                return FileVisitResult.SKIP_SUBTREE;
              }
              Files.createDirectories(staged.resolve(root.relativize(dir)));
            }
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            if (keep(file)) {
              var destination = staged.resolve(root.relativize(file));
              if (!Files.isRegularFile(destination, LinkOption.NOFOLLOW_LINKS)) {
                retain(file, destination, attrs);
              }
            }
            return FileVisitResult.CONTINUE;
          }
        });
  }

  /// Hard-links a retained regular file into the staged tree, so `.git` or a preserved site costs
  /// no copy; the old tree is only moved aside and unlinked. Copies when linking is unsupported.
  private static void retain(Path file, Path destination, BasicFileAttributes attrs)
      throws IOException {
    if (attrs.isRegularFile()) {
      try {
        Files.createLink(destination, file);
        return;
      } catch (UnsupportedOperationException | IOException unsupported) {
        // Fall through to a copy, e.g. on filesystems without hard links.
      }
    }
    Files.copy(file, destination, LinkOption.NOFOLLOW_LINKS, StandardCopyOption.COPY_ATTRIBUTES);
  }

  private static void deleteTree(Path root) throws IOException {
    Files.walkFileTree(
        root,
        new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            Files.delete(file);
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult postVisitDirectory(Path dir, IOException failure)
              throws IOException {
            if (failure != null) {
              throw failure;
            }
            Files.delete(dir);
            return FileVisitResult.CONTINUE;
          }
        });
  }
}
