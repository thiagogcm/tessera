package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The stylesheets and modules shared by the pages of one compilation, hashed and encoded once.
/// Under external output each file is an [Asset] at a content-hashed path, which every page painted
/// with these resources links; under inline output the page holds them.
public final class PageResources {
  private final @Nullable String inlineCss;
  private final List<Asset> stylesheets;
  private final List<String> links;
  private final Map<PageScript, Asset> modules;

  /// The import map entries of each vendored module.
  private final Map<ScriptModule, Map<String, String>> specifiers;

  private final List<Asset> vendored;
  private final Map<ScriptModule, String> workerData;
  private @Nullable String workerRuntime;

  private PageResources(@Nullable String inlineCss, List<Asset> stylesheets) {
    this.inlineCss = inlineCss;
    this.stylesheets = stylesheets;
    links = stylesheets.stream().map(a -> a.path().value()).toList();
    modules = new LinkedHashMap<>();
    specifiers = new LinkedHashMap<>();
    vendored = new ArrayList<>();
    workerData = new LinkedHashMap<>();
  }

  private PageResources(PageResources shared, Asset suffix) {
    inlineCss = null;
    stylesheets = List.of(shared.stylesheets.getFirst(), suffix);
    links = List.of(shared.links.getFirst(), suffix.path().value());
    modules = shared.modules;
    specifiers = shared.specifiers;
    vendored = shared.vendored;
    workerData = shared.workerData;
    workerRuntime = shared.workerRuntime;
  }

  /// The same script graph with a second stylesheet linked after the shared one.
  public PageResources withStylesheet(Asset suffix) {
    return new PageResources(this, suffix);
  }

  /// The published resources for `css` and every module in `behaviors`, in order; a repeated
  /// behavior is encoded once.
  public static PageResources external(
      String css,
      OutputMode.External output,
      Collection<PageScript> behaviors,
      Collection<ScriptModule> workers,
      DiagnosticSink reporter) {
    var base = output.assetBase();
    var resources = new PageResources(null, List.of(stylesheet(output, css)));
    for (var module : ScriptModules.imported(behaviors)) {
      var url =
          resources.publish(base + "/modules", module.name(), module.files(), module.entry());
      resources.specifiers.put(module, Map.of(module.name(), url));
    }
    if (!workers.isEmpty()) {
      var path = hashedPath(base + "/scripts", "workers", WorkerGraph.RUNTIME, ".js");
      resources.vendored.add(Asset.text(path, WorkerGraph.RUNTIME));
      resources.workerRuntime = path;
      for (var worker : workers) {
        var files = new WorkerGraph(worker, reporter).files();
        var url = resources.publish(base + "/workers", worker.name(), files, worker.entry());
        resources.workerData.put(worker, Json.string(url));
      }
    }
    for (var behavior : behaviors) {
      resources.modules.computeIfAbsent(behavior, b -> Asset.text(scriptPath(base, b), b.module()));
    }
    return resources;
  }

  /// Publishes `files` under one content-hashed directory and returns the URL of `entry`.
  private String publish(String base, String name, List<Asset> files, String entry) {
    var directory = ScriptModules.directory(base, name, files);
    var url = "";
    for (var file : files) {
      var published =
          new Asset(OutputPath.of(directory + file.path()), file.contentType(), file.content());
      vendored.add(published);
      if (file.path().value().equals(entry)) {
        url = published.url();
      }
    }
    return url;
  }

  /// The resources one page holds itself. Reports a vendored module it cannot embed to `reporter`.
  public static PageResources inline(
      String css,
      Collection<PageScript> behaviors,
      Collection<ScriptModule> workers,
      DiagnosticSink reporter) {
    var resources = new PageResources(css, List.of());
    if (!workers.isEmpty()) {
      resources.workerRuntime =
          EmbeddedModule.dataUrl(
              "text/javascript; charset=utf-8",
              WorkerGraph.RUNTIME.getBytes(StandardCharsets.UTF_8));
      for (var worker : workers) {
        resources.workerData.put(worker, new WorkerGraph(worker, reporter).embedded());
      }
    }
    for (var module : ScriptModules.imported(behaviors)) {
      resources.specifiers.put(module, EmbeddedModule.specifiers(module, reporter));
    }
    return resources;
  }

  /// The files the pages link: the stylesheets, each module in first-use order, then the files of
  /// each vendored module the scripts import. Inline output links none.
  public List<Asset> assets() {
    var assets = new ArrayList<>(stylesheets);
    assets.addAll(modules.values());
    assets.addAll(vendored);
    return assets;
  }

  /// The import map resolving the vendored modules `behaviors` import, or null for none.
  public @Nullable String importMap(List<PageScript> behaviors, List<ScriptModule> workers) {
    return ScriptModules.importMap(behaviors, specifiers, workers.isEmpty() ? null : workerRuntime);
  }

  public String workerData(ScriptModule worker) {
    return Objects.requireNonNull(workerData.get(worker), worker.name());
  }

  /// External stylesheet URLs in cascade order. Inline output links none.
  public List<String> stylesheets() {
    return links;
  }

  public @Nullable String inlineCss() {
    return inlineCss;
  }

  /// The path of `behavior`'s module, which must be one these resources were built with.
  public String moduleHref(PageScript behavior) {
    return Objects.requireNonNull(modules.get(behavior), behavior.id()).path().value();
  }

  public static Asset stylesheet(OutputMode.External output, String css) {
    return Asset.text(hashedPath(output.assetBase(), "styles", css, ".css"), css);
  }

  private static String scriptPath(String base, PageScript behavior) {
    return hashedPath(
        base + "/scripts", Identifiers.sanitize(behavior.id()), behavior.module(), ".js");
  }

  /// `dir/name-<content hash>ext`, so changed files are never served stale from cache.
  public static String hashedPath(String dir, String name, String content, String extension) {
    var hash = Fnv1a64.updateChars(Fnv1a64.OFFSET_BASIS, content);
    return dir + "/" + name + "-" + Fnv1a64.toBase36Hash(hash) + extension;
  }
}
