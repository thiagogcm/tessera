package dev.nthings.tessera.document;

import com.google.errorprone.annotations.CheckReturnValue;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// ES module emitted once per compiled page, identified by [#id()]. An ID must always have the same
/// source, imports and timing on that page. With `compiler.OutputMode.external` the module is
/// written as a content-hashed file, and each page's script tag references it; otherwise it is
/// inlined as a `<script type="module">`.
///
/// - `imports`: the vendored [ScriptModule]s the module imports by name, which the page's import
///   map resolves.
/// - `blocksRendering`: whether the page waits for the script before it first paints.
public final class PageScript {
  private final String id;
  private final String module;
  private final List<ScriptModule> imports;
  private final boolean blocksRendering;

  private PageScript(
      String id, String module, List<ScriptModule> imports, boolean blocksRendering) {
    if (id.isBlank()) {
      throw new IllegalArgumentException("Page script id cannot be blank");
    }
    this.id = id;
    this.module = Objects.requireNonNull(module);
    this.imports = List.copyOf(imports);
    this.blocksRendering = blocksRendering;
  }

  /// The script `id` running `module`, with no vendored imports.
  public static PageScript of(String id, String module) {
    return new PageScript(id, module, List.of(), false);
  }

  /// Loads the module source bundled as `resource`, resolved relative to the package of `anchor`.
  /// Throws IllegalArgumentException if the resource is missing.
  public static PageScript fromResource(String id, Class<?> anchor, String resource) {
    return of(id, readResource(anchor, resource));
  }

  /// Returns a copy that also imports `modules`, after any earlier imports.
  @CheckReturnValue
  public PageScript withImports(ScriptModule... modules) {
    var all = new ArrayList<>(imports);
    all.addAll(List.of(modules));
    return new PageScript(id, module, all, blocksRendering);
  }

  /// Returns a copy that runs as soon as it loads, and before the page first paints, for a script
  /// that changes how the whole page looks. It can run before the body is parsed, so it must wait
  /// for `DOMContentLoaded` to read the page's elements. Every other script runs after parsing and
  /// does not delay painting.
  @CheckReturnValue
  public PageScript blockingRender() {
    return new PageScript(id, module, imports, true);
  }

  static String readResource(Class<?> anchor, String resource) {
    var input = anchor.getResourceAsStream(resource);
    if (input == null) {
      throw new IllegalArgumentException("Bundled client module not found: " + resource);
    }
    try (input) {
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  public String id() {
    return id;
  }

  public String module() {
    return module;
  }

  public List<ScriptModule> imports() {
    return imports;
  }

  /// Whether the page waits for this script before it first paints; see [#blockingRender()].
  public boolean blocksRendering() {
    return blocksRendering;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof PageScript that
            && Objects.equals(id, that.id)
            && Objects.equals(module, that.module)
            && Objects.equals(imports, that.imports)
            && blocksRendering == that.blocksRendering);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, module, imports, blocksRendering);
  }
}
