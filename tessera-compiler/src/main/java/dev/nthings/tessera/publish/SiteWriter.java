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
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Publishes a complete site on disk. Use a dedicated directory and a single writer per site.
///
/// The writer leaves a `.tessera-site` file in each directory whose files are all its own, and
/// replaces the contents of no other directory. The file lists the paths it published, one a line.
public final class SiteWriter {
  private SiteWriter() {}

  /// How to handle files outside the new build.
  public enum Cleanup {
    /// Remove stale output, keeping top-level dot entries this writer did not publish, such as
    /// `.git`. The directory must be new, hold only dot entries, or have been published by this
    /// writer.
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
      var published = existing ? published(target) : Set.<Path>of();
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
        var files = writeSite(site, staged);
        var marker = staged.resolve(OutputPaths.PUBLICATION_MARKER);
        if (!Files.notExists(marker, LinkOption.NOFOLLOW_LINKS)) {
          // A case-insensitive filesystem may alias a distinct URL to the ownership marker.
          throw new IllegalArgumentException(
              "Reserved publication marker: " + OutputPaths.PUBLICATION_MARKER);
        }
        if (existing) {
          var retained = new Retention(target, staged, cleanup, published);
          Files.walkFileTree(target, retained);
          files.addAll(retained.kept);
          owned &= !retained.foreign;
        }
        if (owned) {
          Files.write(marker, files.stream().map(SiteWriter::line).sorted().toList());
        }
        if (existing) {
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
          try {
            deleteTree(backup);
          } catch (IOException failure) {
            throw new IOException(
                "Published " + target + ", but cannot delete the previous site at " + backup,
                failure);
          }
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
    var realHome = Files.exists(home) ? home.toRealPath() : home;
    var working = Path.of("").toRealPath();
    if (root.getParent() == null
        || home.startsWith(root)
        || realHome.startsWith(root)
        || working.startsWith(root)) {
      throw new IllegalArgumentException(
          "Refusing to replace " + root + ": choose a dedicated output directory");
    }
  }

  /// Whether replacing the contents of `directory` can remove only earlier output: the marker says
  /// so, or there is nothing to remove, as dot entries are kept.
  private static boolean isOwned(Path directory) throws IOException {
    if (isMarked(directory)) {
      return true;
    }
    try (var entries = Files.list(directory)) {
      return entries.allMatch(entry -> directory.relativize(entry).toString().startsWith("."));
    }
  }

  private static boolean isMarked(Path directory) {
    return Files.isRegularFile(
        directory.resolve(OutputPaths.PUBLICATION_MARKER), LinkOption.NOFOLLOW_LINKS);
  }

  /// The files that the marker of `directory` lists, relative to it.
  private static Set<Path> published(Path directory) throws IOException {
    if (!isMarked(directory)) {
      return Set.of();
    }
    return Files.readAllLines(directory.resolve(OutputPaths.PUBLICATION_MARKER)).stream()
        .map(directory.getFileSystem()::getPath)
        .collect(Collectors.toSet());
  }

  /// `file` as the marker lists it.
  private static String line(Path file) {
    return file.toString().replace(file.getFileSystem().getSeparator(), "/");
  }

  /// Writes the site and returns its files, relative to `root`.
  private static Set<Path> writeSite(CompiledSite site, Path root) throws IOException {
    var files = new HashSet<Path>();
    for (var entry : site.pages().entrySet()) {
      files.add(
          writeFile(
              root,
              PageAddress.of(entry.getKey()).outputPath().value(),
              entry.getValue().getBytes(StandardCharsets.UTF_8)));
    }
    for (var file : site.assets().values()) {
      files.add(writeFile(root, file.path().value(), file.content()));
    }
    return files;
  }

  private static Path writeFile(Path root, String urlPath, byte[] content) throws IOException {
    var target = root.resolve(urlPath.substring(1)).normalize();
    if (!target.startsWith(root)) {
      throw new IllegalArgumentException("Output escapes the site directory: " + urlPath);
    }
    Files.createDirectories(Objects.requireNonNull(target.getParent()));
    Files.write(target, content, StandardOpenOption.CREATE_NEW);
    return root.relativize(target);
  }

  /// Carries the files the new build does not replace from the old tree into the staged one.
  private static final class Retention extends SimpleFileVisitor<Path> {
    private final Path root;
    private final Path staged;
    private final Cleanup cleanup;
    private final Set<Path> previous;

    /// The retained files of earlier builds.
    private final Set<Path> kept = new HashSet<>();

    /// Whether a retained file outside the dot entries is not from an earlier build.
    private boolean foreign;

    private Retention(Path root, Path staged, Cleanup cleanup, Set<Path> previous) {
      this.root = root;
      this.staged = staged;
      this.cleanup = cleanup;
      this.previous = previous;
    }

    private static boolean isDotEntry(Path relative) {
      return relative.getName(0).toString().startsWith(".");
    }

    /// Creates only empty directories, which `.git` needs. A file creates the ones that hold it, so
    /// none is left behind by the files of earlier builds.
    @Override
    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
        throws IOException {
      if (dir.equals(root)) {
        return FileVisitResult.CONTINUE;
      }
      var relative = root.relativize(dir);
      if (cleanup == Cleanup.REPLACE && !isDotEntry(relative)) {
        return FileVisitResult.SKIP_SUBTREE;
      }
      try (var entries = Files.list(dir)) {
        if (entries.findAny().isEmpty()) {
          Files.createDirectories(staged.resolve(relative));
        }
      }
      return FileVisitResult.CONTINUE;
    }

    @Override
    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
      var relative = root.relativize(file);
      if (relative.toString().equals(OutputPaths.PUBLICATION_MARKER) && attrs.isRegularFile()) {
        return FileVisitResult.CONTINUE;
      }
      var ours = previous.contains(relative);
      if (cleanup == Cleanup.REPLACE && (ours || !isDotEntry(relative))) {
        return FileVisitResult.CONTINUE;
      }
      var destination = staged.resolve(relative);
      if (Files.isRegularFile(destination, LinkOption.NOFOLLOW_LINKS)) {
        return FileVisitResult.CONTINUE;
      }
      Files.createDirectories(Objects.requireNonNull(destination.getParent()));
      retain(file, destination, attrs);
      if (ours) {
        kept.add(relative);
      } else {
        foreign |= !isDotEntry(relative);
      }
      return FileVisitResult.CONTINUE;
    }

    /// Restores the permissions of the directory last, since they may forbid adding files.
    @Override
    public FileVisitResult postVisitDirectory(Path dir, @Nullable IOException failure)
        throws IOException {
      if (failure != null) {
        throw failure;
      }
      var destination = staged.resolve(root.relativize(dir));
      if (Files.isDirectory(destination, LinkOption.NOFOLLOW_LINKS) && hasPermissions(dir)) {
        Files.setPosixFilePermissions(destination, Files.getPosixFilePermissions(dir));
      }
      return FileVisitResult.CONTINUE;
    }
  }

  private static boolean hasPermissions(Path path) {
    return path.getFileSystem().supportedFileAttributeViews().contains("posix");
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
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
              throws IOException {
            if (!Files.isWritable(dir) && hasPermissions(dir)) {
              Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
            }
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            Files.delete(file);
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult postVisitDirectory(Path dir, @Nullable IOException failure)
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
