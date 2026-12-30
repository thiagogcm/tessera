package dev.nthings.tessera.inspect;

import dev.nthings.tessera.document.GraalWebImage;
import dev.nthings.tessera.internal.resource.ImageArchive;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/// Builds isolated GraalVM Web Images on the application's runtime class path. Arguments are the
/// entry properties file, application classes directory and output directory. Each name.main
/// declares an entry point. A name.include glob declares the application classes and resources it
/// uses. A name.exclude glob can narrow the selection. External dependencies always participate.
/// Without a declared set the entry always rebuilds.
public final class WebImageBuild {
  private static final List<String> FLAGS =
      List.of("--tool:svm-wasm", "-H:+UnlockExperimentalVMOptions", "-H:-AutoRunVM");

  private WebImageBuild() {}

  /// Invoked by the build before publishing the site. The build owns the output directory.
  public static void main(String[] args)
      throws IOException, InterruptedException, URISyntaxException {
    if (args.length != 3) {
      throw new IllegalArgumentException(
          "Expected entries.properties, classes and output directory");
    }
    var properties = new Properties();
    try (var reader = Files.newBufferedReader(Path.of(args[0]))) {
      properties.load(reader);
    }
    var app = Path.of(args[1]).toRealPath();
    var output = Files.createDirectories(Path.of(args[2]).toAbsolutePath());
    var dependencies = new ArrayList<Path>();
    for (var item :
        Objects.requireNonNull(System.getProperty("java.class.path"))
            .split(Pattern.quote(File.pathSeparator))) {
      var path = Path.of(item).toRealPath();
      if (!path.equals(app)) {
        dependencies.add(path);
      }
    }
    var home = Path.of(Objects.requireNonNull(System.getProperty("java.home")));
    var executable = home.resolve("bin/native-image");
    var tool = new Fingerprint();
    tool.file(home.resolve("release"));
    tool.file(executable);
    tool.tree(home.resolve("lib/svm/builder"));
    var optimizer =
        Arrays.stream(
                Objects.requireNonNull(System.getenv("PATH"))
                    .split(Pattern.quote(File.pathSeparator)))
            .map(path -> Path.of(path, "wasm-opt"))
            .filter(Files::isExecutable)
            .findFirst()
            .orElseThrow(() -> new IOException("Install Binaryen and put wasm-opt on PATH"));
    tool.file(optimizer);
    for (var option :
        List.of("JAVA_TOOL_OPTIONS", "NATIVE_IMAGE_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS")) {
      tool.value(Objects.toString(System.getenv(option), ""));
    }
    tool.value(FLAGS.toString());
    tool.value(Boolean.toString(Boolean.getBoolean("tessera.sources")));
    var tools = tool.finish();
    var libraries = dependencies(dependencies);
    var entries =
        properties.stringPropertyNames().stream()
            .filter(k -> k.endsWith(".main"))
            .map(k -> k.substring(0, k.length() - 5))
            .sorted()
            .toList();
    if (entries.isEmpty()) {
      throw new IllegalArgumentException("Declare an entry with name.main");
    }
    for (var name : entries) {
      if (!name.matches("[a-zA-Z0-9][a-zA-Z0-9_-]*")) {
        throw new IllegalArgumentException("Invalid entry name " + name);
      }
      var stage = Files.createTempDirectory(output, "building-");
      try {
        var main = Objects.requireNonNull(properties.getProperty(name + ".main"));
        var include = properties.getProperty(name + ".include", "");
        var exclude = properties.getProperty(name + ".exclude", "");
        var isolated = Files.createDirectory(stage.resolve("classes"));
        isolate(app, isolated, include, exclude);
        if (!Files.isRegularFile(isolated.resolve(main.replace('.', '/') + ".class"))) {
          throw new IllegalArgumentException("Missing main class in " + name + ": " + main);
        }
        var contents = new Fingerprint();
        contents.value(main);
        contents.tree(isolated);
        var inputs = contents.finish();
        var destination = output.resolve(name + ".twi");
        String reason =
            include.isBlank()
                ? "undeclared inputs"
                : decision(destination, tools, libraries, inputs);
        boolean reuse = reason.isEmpty();
        var message = name + (reuse ? " reuse verified pair" : " rebuild " + reason);
        System.out.println("Tessera Web Image " + message);
        var report = System.getenv("TESSERA_IMAGE_REPORT");
        if (report != null) {
          Files.writeString(
              Path.of(report),
              message + "\n",
              StandardCharsets.UTF_8,
              java.nio.file.StandardOpenOption.APPEND);
        }
        if (reuse) {
          continue;
        }
        var classpath = new ArrayList<String>();
        classpath.add(isolated.toString());
        dependencies.forEach(path -> classpath.add(path.toString()));
        var file = stage.resolve("image.args");
        SourceOverlay.arguments(
            file,
            String.join(File.pathSeparator, classpath),
            new String[] {file.toString(), isolated.toString()});
        var command = new ArrayList<String>();
        command.add(executable.toString());
        command.addAll(FLAGS);
        command.addAll(List.of("@" + file, "-o", stage.resolve(name).toString(), main));
        var process = new ProcessBuilder(command).directory(stage.toFile()).inheritIO().start();
        try {
          if (process.waitFor() != 0) {
            throw new IOException("Web Image build failed for " + name);
          }
        } finally {
          if (process.isAlive()) {
            process.destroyForcibly();
          }
        }
        var bundle =
            GraalWebImage.read(name, stage.resolve(name + ".js"), stage.resolve(name + ".js.wasm"));
        new ImageArchive(tools, libraries, inputs, bundle).publish(destination);
      } finally {
        try (var stream = Files.walk(stage)) {
          for (var path : stream.sorted(Comparator.reverseOrder()).toList()) {
            Files.deleteIfExists(path);
          }
        }
      }
    }
  }

  private static String decision(Path file, String tools, String libraries, String inputs) {
    if (!Files.isRegularFile(file)) {
      return "missing image";
    }
    try {
      var pair = ImageArchive.read(file);
      if (!pair.toolchain().equals(tools)) {
        return "toolchain or options changed";
      }
      if (!pair.dependencies().equals(libraries)) {
        return "dependencies changed";
      }
      if (!pair.inputs().equals(inputs)) {
        return "entry classes or resources changed";
      }
      return "";
    } catch (IOException | IllegalArgumentException damaged) {
      return "damaged image";
    }
  }

  private static void isolate(Path app, Path target, String include, String exclude)
      throws IOException {
    var accept =
        FileSystems.getDefault().getPathMatcher("glob:" + (include.isBlank() ? "**" : include));
    var reject = FileSystems.getDefault().getPathMatcher("glob:" + exclude);
    try (var paths = Files.walk(app)) {
      for (var path : paths.filter(Files::isRegularFile).toList()) {
        var relative = app.relativize(path);
        if (!accept.matches(relative) || reject.matches(relative)) {
          continue;
        }
        var dest = target.resolve(relative);
        Files.createDirectories(Objects.requireNonNull(dest.getParent()));
        Files.copy(path, dest);
      }
    }
  }

  // Archive timestamps are not build inputs. Preserve class path order and entry content.
  private static String dependencies(List<Path> dependencies) throws IOException {
    var fingerprint = new Fingerprint();
    for (var path : dependencies) {
      fingerprint.value(path.toString());
      if (Files.isDirectory(path)) {
        fingerprint.tree(path);
      } else {
        try (var jar = new ZipFile(path.toFile())) {
          for (var item :
              jar.stream()
                  .filter(e -> !e.isDirectory())
                  .sorted(Comparator.comparing(java.util.zip.ZipEntry::getName))
                  .toList()) {
            fingerprint.value(item.getName());
            try (var content = Objects.requireNonNull(jar.getInputStream(item))) {
              fingerprint.bytes(content);
            }
          }
        }
      }
    }
    return fingerprint.finish();
  }

  private static final class Fingerprint {
    private final MessageDigest digest;

    private Fingerprint() {
      try {
        digest = MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException impossible) {
        throw new IllegalStateException(impossible);
      }
    }

    void value(String value) {
      digest.update(value.getBytes(StandardCharsets.UTF_8));
      digest.update((byte) 0);
    }

    void bytes(java.io.InputStream in) throws IOException {
      var part = new Fingerprint();
      in.transferTo(new DigestOutputStream(OutputStream.nullOutputStream(), part.digest));
      value(part.finish());
    }

    void file(Path path) throws IOException {
      try (var in = Files.newInputStream(path)) {
        bytes(in);
      }
    }

    void tree(Path root) throws IOException {
      try (var paths = Files.walk(root)) {
        for (var path : paths.filter(Files::isRegularFile).sorted().toList()) {
          value(root.relativize(path).toString());
          file(path);
        }
      }
    }

    String finish() {
      return HexFormat.of().formatHex(digest.digest());
    }
  }
}
