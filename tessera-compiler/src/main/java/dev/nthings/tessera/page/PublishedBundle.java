package dev.nthings.tessera.page;

import dev.nthings.tessera.document.WasmActivation;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A browser application that a page mounts: the files behind one bundle entry and when they load.
///
/// - `page`: the output path of the page, or null for a standalone document.
/// - `entry`: the entry name of the bundle.
/// - `resources`: resource ids mapped to output paths. The shared `bootstrap` runs on page load;
///   `entry.launcher` and `entry.image` start together at the first trigger across all hosts; the
///   application fetches its own named dependencies. The paths of embedded output identify payloads
///   inside the HTML. Entries can share a path.
/// - `activationBytes`: the external bytes an activation loads, without the bootstrap. Zero for
///   embedded output.
/// - `triggers`: what starts the application.
public record PublishedBundle(
    @Nullable String page,
    String entry,
    Map<String, String> resources,
    long activationBytes,
    List<WasmActivation> triggers) {
  public PublishedBundle {
    resources = Collections.unmodifiableMap(new LinkedHashMap<>(resources));
    triggers = List.copyOf(triggers);
  }
}
