package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.resource.ModuleFiles.Source;
import dev.nthings.tessera.internal.resource.ModuleReferences.Kind;
import dev.nthings.tessera.internal.resource.ModuleReferences.Reference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Walk the declared entry in dependency order. No worker has the document's import map.
final class WorkerGraph {
  private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

  static final String RUNTIME =
      PageScript.fromResource("workers", WorkerGraph.class, "workers.js").module();

  private record Link(Reference reference, OutputPath target) {}

  private record Visit(Source source, Iterator<Reference> remaining, List<Link> links) {
    Visit(Source source) {
      this(source, ModuleReferences.of(source.text).iterator(), new ArrayList<>());
    }
  }

  private final List<Visit> ordered = new ArrayList<>();

  WorkerGraph(ScriptModule worker, DiagnosticSink reporter) {
    var module = new ModuleFiles(worker, "invalid-worker-module", reporter);
    var entry = module.entry();
    if (!ModuleFiles.script(entry.file)) {
      throw new IllegalArgumentException(
          "Worker entry must have a JavaScript content type: " + entry.file.path());
    }
    var complete = new HashSet<OutputPath>();
    var active = new HashSet<OutputPath>();
    var stack = new ArrayDeque<Visit>();
    stack.push(new Visit(entry));
    active.add(entry.file.path());
    while (!stack.isEmpty()) {
      var visit = stack.getFirst();
      var source = visit.source();
      if (!visit.remaining().hasNext()) {
        stack.pop();
        active.remove(source.file.path());
        complete.add(source.file.path());
        ordered.add(visit);
        continue;
      }
      var reference = visit.remaining().next();
      var target = resolve(source, reference);
      if (target == null) {
        continue;
      }
      if (active.contains(target.path())) {
        source.report(
            reference,
            target.path().value(),
            "This reference creates a cycle in the worker.",
            "Move shared code into a dependency that does not import either caller.");
        continue;
      }
      visit.links().add(new Link(reference, target.path()));
      if (!complete.contains(target.path())) {
        active.add(target.path());
        stack.push(new Visit(source.child(target)));
      }
    }
  }

  List<Asset> files() {
    return ordered.stream().map(visit -> visit.source().file).toList();
  }

  /// Data for workers.js. Each path owns one slot, independent of content equality and the number
  /// of incoming edges. The worker creates its own object URLs in this order.
  String embedded() {
    var slots = new HashMap<OutputPath, Integer>();
    var files = new StringBuilder("[");
    for (var visit : ordered) {
      if (!slots.isEmpty()) {
        files.append(',');
      }
      var file = visit.source().file;
      files.append('[').append(Json.string(file.contentType())).append(',');
      if (ModuleFiles.script(file)) {
        files.append(parts(visit, slots));
      } else {
        // Base64 has no characters that need JSON or HTML escaping.
        files.append('"').append(Base64.getEncoder().encodeToString(file.content())).append('"');
      }
      files.append(']');
      slots.put(file.path(), slots.size());
    }
    // HTML's script data state also recognizes comments and mixed-case closing tags.
    return files.append(']').toString().replace("<", "\\u003c");
  }

  /// The source as strings interleaved with the slot numbers of earlier dependencies. Only the
  /// literal is replaced. Neither path length nor depth duplicates the module's bytes.
  private static String parts(Visit visit, Map<OutputPath, Integer> slots) {
    var source = visit.source().text;
    var parts = new StringJoiner(",", "[", "]");
    var copied = 0;
    for (var link : visit.links()) {
      parts.add(Json.string(source.substring(copied, link.reference().start())));
      parts.add(Objects.requireNonNull(slots.get(link.target())).toString());
      copied = link.reference().end();
    }
    return parts.add(Json.string(source.substring(copied))).toString();
  }

  private static @Nullable Asset resolve(Source source, Reference reference) {
    var path = reference.specifier();
    switch (reference.kind()) {
      case IMPORT, FILE -> {
        if (path.startsWith("/") || SCHEME.matcher(path).find()) {
          source.report(
              reference,
              null,
              "Workers require module-relative dependencies.",
              "Include the file in the worker build and reference it with a relative path.");
        } else if (reference.kind() == Kind.IMPORT
            && !path.startsWith("./")
            && !path.startsWith("../")) {
          source.report(
              reference,
              null,
              "A worker cannot resolve a bare import through the page's import map.",
              "Bundle the dependency or import it using a relative path such as ./lib.js.");
        } else if (path.isEmpty()
            || !path.equals(path.strip())
            || path.indexOf('%') >= 0
            || path.indexOf('\\') >= 0
            || path.indexOf('#') >= 0
            || path.indexOf('?') >= 0) {
          source.report(
              reference,
              null,
              "This URL cannot identify one worker file.",
              "Use a plain relative file path without escapes, a query or a fragment.");
        } else {
          var target = source.resolve(reference);
          if (target != null && reference.kind() == Kind.IMPORT && !ModuleFiles.script(target)) {
            source.report(
                reference,
                target.path().value(),
                "Only JavaScript modules can be imported by this worker.",
                "Load binary assets with fetch(new URL(\"./file.wasm\", import.meta.url)).");
          } else {
            return target;
          }
        }
      }
      case COMPUTED, DYNAMIC ->
          source.report(
              reference,
              null,
              "A worker dependency must be known before starting the worker.",
              "Use a static import with a literal relative path or bundle the dependency.");
      case COMPUTED_URL, META_URL, RESOLVE ->
          source.report(
              reference,
              null,
              "This use of import.meta cannot locate a worker asset.",
              "Use a literal URL such as new URL(\"./file.wasm\", import.meta.url).");
    }
    return null;
  }
}
