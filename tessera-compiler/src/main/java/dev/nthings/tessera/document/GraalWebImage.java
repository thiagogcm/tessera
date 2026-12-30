package dev.nthings.tessera.document;

import dev.nthings.tessera.internal.diagnostic.SourceCapture;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/// Imports output from the pinned GraalVM Web Image toolchain built with `-H:-AutoRunVM`. The
/// compiler consumes the returned bundle without invoking the toolchain.
public final class GraalWebImage {
  private static final String LOADER =
      """
      async function wasmInstantiate(config, args) {
          const wasmPath = config.wasm_path || runtime.getCurrentFile() + ".wasm";
          const file = await runtime.fetchData(wasmPath);
          const result = await WebAssembly.instantiate(file, wasmImports);
      """;

  private static final String VERIFIED_LOADER =
      """
      async function wasmInstantiate(config, args) {
          const file = config.tesseraWasmBytes;
          if (!(file instanceof ArrayBuffer)) throw new Error("Tessera requires a verified WebAssembly image.");
          // The import through which a Java thread waits, in an image that starts threads.
          for (const name in wasmImports.jsbody) {
              if (name.startsWith("_Fiber.suspendStack_") && WebAssembly.Suspending) {
                  wasmImports.jsbody[name] = new WebAssembly.Suspending(wasmImports.jsbody[name]);
              }
          }
          const result = await WebAssembly.instantiate(file, wasmImports);
      """;

  private static final String EXPORT =
      """
      (function() {
      globalThis["GraalVM"] = GraalVM;
      })();\
      """;

  private GraalWebImage() {}

  /// Reads the classic `js` launcher and its corresponding `wasm` image. Only the launcher and
  /// binary are imported. Throws IllegalArgumentException for an unsupported launcher layout and
  /// UncheckedIOException if the supplied files cannot be read.
  public static WasmBundle read(Path launcher, Path image) {
    try {
      var source = Files.readString(launcher);
      // Check the actual launcher, even if a different build left it in target. A release
      // publication that reuses an inspection build must not expose source information.
      if (source.contains("dev.nthings.tessera.sources")
          && SourceProvenance.current() == SourceCapture.NONE
          && !Boolean.getBoolean("tessera.sources")) {
        throw new IllegalArgumentException(
            "This Web Image includes Java source locations. Rebuild without --reuse for publication or use --sources for development.");
      }
      var position = source.indexOf(LOADER);
      if (position < 0
          || position != source.lastIndexOf(LOADER)
          || !source.stripTrailing().endsWith(EXPORT)
          || !source.contains("GraalVM.Config = Config;")
          || !source.contains("data.wasm = await wasmInstantiate(config, vmArgs);")) {
        throw new IllegalArgumentException(
            "Unsupported GraalVM Web Image launcher layout: "
                + launcher
                + ". Build with the pinned Web Image toolchain and -H:-AutoRunVM.");
      }
      var verified =
          source.substring(0, position)
              + VERIFIED_LOADER
              + source.substring(position + LOADER.length());
      return new WasmBundle(verified.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(image));
    } catch (IOException failure) {
      throw new UncheckedIOException(
          "Cannot read GraalVM Web Image " + launcher + " and " + image, failure);
    }
  }
}
