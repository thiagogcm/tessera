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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Walk the declared entry in dependency order. No worker has the document's import map.
final class WorkerGraph {
  private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

  static final String RUNTIME =
      PageScript.fromResource("workers", WorkerGraph.class, "workers.js").module();

  private WorkerGraph() {}

  private record Visit(Source source, Iterator<Reference> remaining) {
    Visit(Source source) {
      this(source, ModuleReferences.of(source.text).iterator());
    }
  }

  static List<Asset> files(ScriptModule worker, DiagnosticSink reporter) {
    var module = new ModuleFiles(worker, "invalid-worker-module", reporter);
    var entry = module.entry();
    if (!ModuleFiles.script(entry.file)) {
      throw new IllegalArgumentException(
          "Worker entry must have a JavaScript content type: " + entry.file.path());
    }
    var files = new ArrayList<Asset>();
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
        files.add(source.file);
        continue;
      }
      var reference = visit.remaining().next();
      var target = resolve(source, reference);
      if (target == null || complete.contains(target.path())) {
        continue;
      }
      if (active.add(target.path())) {
        stack.push(new Visit(source.child(target)));
      } else {
        source.report(
            reference,
            target.path().value(),
            "This reference creates a cycle in the worker.",
            "Move shared code into a dependency that does not import either caller.");
      }
    }
    return files;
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
