package dev.nthings.tessera.cli.publication;

import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// A worker loads classes and resources from its private copy. Maven can replace target/classes or
/// a reactor JAR without taking the CLI lock. Re-read the original inputs before committing a
/// publication, including the Web Image archives that projects open directly from their modules.
public record ProjectInputs(
    String runtime, List<String> entries, boolean sourceProfile, String fingerprint) {
  public static Reply changed(Project project, Request.Publish request) {
    boolean prepare = request.output().isEmpty();
    var retry = new ArrayList<String>();
    retry.add(prepare ? "prepare" : "build");
    if (!prepare) {
      retry.addAll(List.of("--output", request.output()));
    }
    if (request.sizes()) {
      retry.add("--sizes");
    }
    if (prepare != request.sources()) {
      retry.add(prepare ? "--release" : "--sources");
    }
    return Reply.fail(
        4,
        "project.inputsChanged",
        "Project inputs changed during publication. Wait for other builds to finish and retry.",
        List.of(project.command(retry.toArray(String[]::new))));
  }

  /// Copies the runtime files and returns the class path of the copy. Throws NoSuchFileException
  /// when another build removes a file meanwhile.
  public static String freeze(Path root, Path classes, Path runtime, boolean sources, Path work)
      throws IOException {
    var entries = entries(root, classes, runtime);
    String fingerprint;
    try {
      fingerprint = scan(root, entries, sources, work);
    } catch (UncheckedIOException failure) {
      throw failure.getCause();
    }
    var inputs = new ProjectInputs(runtime.toString(), entries, sources, fingerprint);
    Files.writeString(work.resolve("inputs.json"), Packaged.JSON.toJson(inputs));
    var path = new ArrayList<String>();
    for (int index = 0; index < entries.size(); index++) {
      path.add(copy(work, index, Path.of(entries.get(index))).toString());
    }
    return String.join(File.pathSeparator, path);
  }

  public static ProjectInputs read(Path work) throws IOException {
    return Packaged.JSON.fromJson(
        Files.readString(work.resolve("inputs.json")), ProjectInputs.class);
  }

  public boolean unchanged(Path root) {
    try {
      var current = entries(root, Path.of(entries.getFirst()), Path.of(runtime));
      return current.equals(entries)
          && fingerprint.equals(scan(root, current, sourceProfile, null));
    } catch (IOException | UncheckedIOException unavailable) {
      return false;
    }
  }

  private static List<String> entries(Path root, Path classes, Path runtime) throws IOException {
    var result = new ArrayList<String>();
    result.add(classes.toString());
    for (var item : Files.readString(runtime).strip().split(File.pathSeparator)) {
      if (item.isEmpty()) {
        continue;
      }
      if (item.endsWith("*")) {
        var directory = root.resolve(item.substring(0, item.length() - 1));
        try (var files = Files.list(directory)) {
          files
              .filter(file -> file.toString().endsWith(".jar"))
              .sorted()
              .map(Path::toString)
              .forEach(result::add);
        }
      } else {
        result.add(root.resolve(item).normalize().toString());
      }
    }
    return List.copyOf(result);
  }

  private static Path copy(Path work, int index, Path origin) {
    return work.resolve("cp" + index).resolve(origin.getFileName());
  }

  private static String scan(Path root, List<String> entries, boolean sources, @Nullable Path work)
      throws IOException {
    var digest = sha256();
    var modules = new LinkedHashSet<Path>();
    modules.add(root);
    for (int index = 0; index < entries.size(); index++) {
      var origin = Path.of(entries.get(index));
      var parent = origin.getParent();
      if (parent != null && parent.startsWith(root) && parent.endsWith("target")) {
        modules.add(Objects.requireNonNull(parent.getParent()));
      }
      var name = Objects.requireNonNull(origin.getFileName());
      var copy = work == null ? null : copy(work, index, origin);
      var key = index + "/" + name;
      if (Files.isDirectory(origin)) {
        if (copy != null) {
          Files.createDirectories(copy);
        }
        try (var files = Files.walk(origin, java.nio.file.FileVisitOption.FOLLOW_LINKS)) {
          for (var file : files.filter(Files::isRegularFile).sorted().toList()) {
            var relative = origin.relativize(file);
            transfer(
                digest, key + "/" + relative, file, copy == null ? null : copy.resolve(relative));
          }
        }
      } else {
        transfer(digest, key, origin, copy);
      }
    }
    for (var module : modules) {
      var folder = module.resolve(Project.outputs(sources));
      if (Files.isDirectory(folder)) {
        try (var images = Files.list(folder)) {
          for (var image : images.filter(p -> p.toString().endsWith(".twi")).sorted().toList()) {
            transfer(digest, root.relativize(image).toString(), image, null);
          }
        }
      }
    }
    return HexFormat.of().formatHex(digest.digest());
  }

  private static void transfer(MessageDigest digest, String key, Path file, @Nullable Path copy)
      throws IOException {
    digest.update(key.replace(File.separatorChar, '/').getBytes(StandardCharsets.UTF_8));
    digest.update((byte) 0);
    if (copy != null) {
      Files.createDirectories(Objects.requireNonNull(copy.getParent()));
    }
    var bytes = sha256();
    try (var in = Files.newInputStream(file);
        var out =
            new DigestOutputStream(
                copy == null ? OutputStream.nullOutputStream() : Files.newOutputStream(copy),
                bytes)) {
      in.transferTo(out);
    }
    digest.update(bytes.digest());
  }

  static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
