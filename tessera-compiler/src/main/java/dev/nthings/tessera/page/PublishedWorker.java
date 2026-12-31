package dev.nthings.tessera.page;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A dedicated worker that a page declares, and the files its entry can reach. Embedded output
/// publishes no worker files: the page holds them as the [EmbeddedResource] with the worker's name.
///
/// - `page`: the output path of the page, or null for a standalone document.
/// - `name`: the name with which the page starts the worker.
/// - `resources`: resource ids mapped to output paths. An id is `<name>:<path>`, with the path of
///   the file inside the module, such as `sum:lib/add.wasm`. It stays the same when the content,
///   and with it the hashed output path, changes.
/// - `bytes`: the size of these files together. The worker requests the entry and its imports when
///   it starts, and its own code decides when to request the other files.
public record PublishedWorker(
    @Nullable String page, String name, Map<String, String> resources, long bytes) {
  public PublishedWorker {
    resources = Collections.unmodifiableMap(new LinkedHashMap<>(resources));
  }
}
