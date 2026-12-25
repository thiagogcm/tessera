package dev.nthings.site.content;

import dev.nthings.site.examples.Codebase;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipInputStream;
import org.jspecify.annotations.Nullable;

/// Reads the documentation directory of each project from Git, without a checkout.
final class Sources {

  /// The files under a repository's documentation directory, by path inside it, and its Java files,
  /// by path in the repository.
  record Tree(
      String repository,
      Project.Revision revision,
      List<LocalDate> commits,
      TreeMap<String, byte[]> files,
      Codebase code) {
    String text(String path) {
      var content = files.get(path);
      if (content == null) {
        throw new IllegalStateException(repository + " has no " + path);
      }
      return new String(content, StandardCharsets.UTF_8);
    }
  }

  private final Path cache;
  private final @Nullable Path local;

  /// Keeps bare clones in `cache`. With `local`, reads `origin/<branch>` of the clones that sit in
  /// that directory instead of fetching anything.
  Sources(Path cache, @Nullable Path local) {
    this.cache = cache;
    this.local = local;
  }

  List<Tree> read(List<String> repositories, String branch, String docs) {
    var trees = new ArrayList<Tree>();
    for (var repository : repositories) {
      trees.add(read(repository, branch, docs));
    }
    return trees;
  }

  private Tree read(String repository, String branch, String docs) {
    var name = repository.substring(repository.lastIndexOf('/') + 1);
    Path clone;
    String ref;
    if (local != null) {
      clone = local.resolve(name);
      ref = "origin/" + branch;
    } else {
      clone = cache.resolve(name + ".git");
      ref = branch;
      if (Files.isDirectory(clone)) {
        git(clone, "fetch", "--quiet", "origin", "+" + branch + ":" + branch);
      } else {
        git(null, "clone", "--quiet", "--bare", "--branch", branch, repository, clone.toString());
      }
    }
    var commits = text(git(clone, "log", "--since=1 year ago", "--format=%cs", ref));
    var documentation = new TreeMap<String, byte[]>();
    var code = new HashMap<String, String>();
    files(git(clone, "archive", "--format=zip", ref))
        .forEach((path, content) -> {
          if (path.startsWith(docs + "/")) {
            documentation.put(path.substring(docs.length() + 1), content);
          } else if (path.endsWith(".java")) {
            code.put(path, new String(content, StandardCharsets.UTF_8));
          }
        });
    return new Tree(
        repository,
        revision(clone, ref),
        commits.lines().map(LocalDate::parse).toList(),
        documentation,
        new Codebase(code));
  }

  /// The last commit of `ref` in the repository at `directory`.
  static Project.Revision revision(Path directory, String ref) {
    var head = text(git(directory, "log", "-1", "--format=%h %cs", ref)).split(" ");
    return new Project.Revision(head[0], LocalDate.parse(head[1]));
  }

  private static String text(byte[] output) {
    return new String(output, StandardCharsets.UTF_8).strip();
  }

  private static Map<String, byte[]> files(byte[] zip) {
    var files = new HashMap<String, byte[]>();
    try (var entries = new ZipInputStream(new ByteArrayInputStream(zip))) {
      for (var entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
        if (!entry.isDirectory()) {
          files.put(entry.getName(), entries.readAllBytes());
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return files;
  }

  private static byte[] git(@Nullable Path directory, String... arguments) {
    var command = new ArrayList<String>();
    command.add("git");
    if (directory != null) {
      command.addAll(List.of("-C", directory.toString()));
    }
    command.addAll(List.of(arguments));
    try {
      var process =
          new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
      var output = process.getInputStream().readAllBytes();
      var exit = process.waitFor();
      if (exit != 0) {
        throw new IllegalStateException(String.join(" ", command) + " exited with " + exit);
      }
      return output;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
