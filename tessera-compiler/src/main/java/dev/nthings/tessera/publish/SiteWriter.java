package dev.nthings.tessera.publish;

import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.resource.OutputPaths;
import dev.nthings.tessera.site.CompiledSite;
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
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/// Publishes a complete site on disk. Use a dedicated directory and a single writer per site.
///
/// The writer leaves a `.tessera-site` file in each directory whose files are all its own, and
/// replaces the contents of no other directory.
public final class SiteWriter {
  private SiteWriter() {}

  /// How to handle files outside the new build.
  public enum Cleanup {
    /// Remove stale output, keeping top-level dot entries such as `.git`. The directory must be
    /// new, hold only dot entries, or have been published by this writer.
    REPLACE,
    /// Also retain other files, in any directory. A file/directory conflict aborts publication.
    PRESERVE
  }

  /// Publishes with [Cleanup#REPLACE].
  public static void writeToDirectory(CompiledSite site, Path outputDirectory) {
    writeToDirectory(site, outputDirectory, Cleanup.REPLACE);
  }

  /// Stages the complete tree beside the destination before replacing it. Two atomic moves are
  /// needed for an existing directory, so readers may briefly see no directory. Restores the old
  /// tree if the second move fails. Requires a filesystem supporting atomic directory moves.
  ///
  /// Throws IllegalArgumentException, leaving the directory as it was, if it is the root, home or
  /// working directory or one of their parents, or if `cleanup` is [Cleanup#REPLACE] and it holds
  /// files this writer did not publish.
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
      var owned = !existing || isOwned(target);
      if (!owned && cleanup == Cleanup.REPLACE) {
        throw new IllegalArgumentException(
            "Refusing to replace "
                + target
                + ": it holds files SiteWriter did not publish. Choose a new directory, empty this"
                + " one, or pass Cleanup.PRESERVE to keep them");
      }
      var work = Files.createTempDirectory(parent, ".tessera-");
      var backup = work.resolve("previous");
      try {
        var staged = Files.createDirectory(work.resolve("site"));
        writeSite(site, staged);
        var marker = staged.resolve(OutputPaths.PUBLICATION_MARKER);
        if (owned) {
          Files.createFile(marker);
        } else if (!Files.notExists(marker, LinkOption.NOFOLLOW_LINKS)) {
          // A case-insensitive filesystem may alias a distinct URL to the ownership marker.
          throw new IllegalArgumentException(
              "Reserved publication marker: " + OutputPaths.PUBLICATION_MARKER);
        }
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

  /// Whether replacing the contents of `directory` can remove only earlier output: the marker says
  /// so, or there is nothing to remove, as dot entries are kept.
  private static boolean isOwned(Path directory) throws IOException {
    if (Files.isRegularFile(
        directory.resolve(OutputPaths.PUBLICATION_MARKER), LinkOption.NOFOLLOW_LINKS)) {
      return true;
    }
    try (var entries = Files.list(directory)) {
      return entries.allMatch(entry -> directory.relativize(entry).toString().startsWith("."));
    }
  }

  private static void writeSite(CompiledSite site, Path root) throws IOException {
    for (var entry : site.pages().entrySet()) {
      writeFile(
          root,
          PageAddress.of(entry.getKey()).outputPath().value(),
          entry.getValue().getBytes(StandardCharsets.UTF_8));
    }
    for (var file : site.assets().values()) {
      writeFile(root, file.path().value(), file.content());
    }
  }

  private static void writeFile(Path root, String urlPath, byte[] content) throws IOException {
    var target = root.resolve(urlPath.substring(1)).normalize();
    if (!target.startsWith(root)) {
      throw new IllegalArgumentException("Output escapes the site directory: " + urlPath);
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
    List<Path> tree;
    try (var paths = Files.walk(root)) {
      tree = paths.sorted(Comparator.reverseOrder()).toList();
    }
    for (var path : tree) {
      Files.delete(path);
    }
  }
}
