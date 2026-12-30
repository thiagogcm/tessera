package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.document.WasmBundle;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/// One atomic file for the input fingerprints and the exact pair that publication imports.
public record ImageArchive(
    String toolchain, String dependencies, String inputs, WasmBundle bundle) {
  private static final String FORMAT = "Tessera Web Image 1";

  public static ImageArchive read(Path file) throws IOException {
    try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
      if (!FORMAT.equals(in.readUTF())) {
        throw new IOException("Unknown Web Image format");
      }
      var tools = in.readUTF();
      var dependencies = in.readUTF();
      var inputs = in.readUTF();
      var script = in.readUTF();
      var wasm = in.readUTF();
      int length = in.readInt();
      if (length <= 0 || length >= Files.size(file)) {
        throw new IOException("Invalid launcher length");
      }
      var name = java.util.Objects.requireNonNull(file.getFileName()).toString();
      var entry = name.endsWith(".twi") ? name.substring(0, name.length() - 4) : name;
      var bundle = new WasmBundle(entry, in.readNBytes(length), in.readAllBytes());
      if (!script.equals(bundle.launcherIntegrity()) || !wasm.equals(bundle.imageIntegrity())) {
        throw new IOException("Web Image integrity check failed for " + file);
      }
      return new ImageArchive(tools, dependencies, inputs, bundle);
    }
  }

  public void publish(Path file) throws IOException {
    var temp = Files.createTempFile(file.resolveSibling("."), "image-", ".tmp");
    try {
      try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
        out.writeUTF(FORMAT);
        out.writeUTF(toolchain);
        out.writeUTF(dependencies);
        out.writeUTF(inputs);
        out.writeUTF(bundle.launcherIntegrity());
        out.writeUTF(bundle.imageIntegrity());
        var js = bundle.launcher();
        out.writeInt(js.length);
        out.write(js);
        out.write(bundle.image());
      }
      Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temp);
    }
  }
}
