package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import dev.nthings.tessera.page.PublishedWorker;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// The stylesheets and modules shared by the pages of one compilation, hashed and encoded once.
/// Under external output each file is an [Asset] at a content-hashed path, which every page painted
/// with these resources links; under inline output the page holds them.
public final class PageResources {
  private final @Nullable String inlineCss;
  private final List<Asset> stylesheets;
  private final Scripts scripts;

  /// The scripts of a compilation, which all its stylesheets share.
  private static final class Scripts {
    private final BasePath basePath;

    private Scripts(BasePath basePath) {
      this.basePath = basePath;
    }

    /// The published module of each page script.
    private final Map<PageScript, Asset> modules = new LinkedHashMap<>();

    /// The import map entries of each vendored module.
    private final Map<ScriptModule, Map<String, String>> specifiers = new LinkedHashMap<>();

    /// The published files of the vendored modules and workers.
    private final List<Asset> vendored = new ArrayList<>();

    /// The JSON from which `workers.js` starts each worker.
    private final Map<ScriptModule, String> workerData = new LinkedHashMap<>();

    /// The published files of each worker, by their path inside its module.
    private final Map<ScriptModule, Map<OutputPath, Asset>> workerFiles = new LinkedHashMap<>();

    /// The URL of `workers.js`, or null without workers.
    private @Nullable String workerRuntime;

    /// Publishes `files` of `module` under one content-hashed directory, by their path inside it.
    private Map<OutputPath, Asset> publish(String base, ScriptModule module, List<Asset> files) {
      var directory = directory(base, module.name(), files);
      var published = new LinkedHashMap<OutputPath, Asset>();
      for (var file : files) {
        published.put(
            file.path(),
            new Asset(OutputPath.of(directory + file.path()), file.contentType(), file.content()));
      }
      vendored.addAll(published.values());
      return published;
    }

    /// The URL of the entry of `module` among its `published` files.
    private String entry(ScriptModule module, Map<OutputPath, Asset> published) {
      var entry = Objects.requireNonNull(published.get(OutputPath.of(module.entry())));
      return basePath.url(entry.url());
    }
  }

  private PageResources(@Nullable String inlineCss, List<Asset> stylesheets, Scripts scripts) {
    this.inlineCss = inlineCss;
    this.stylesheets = stylesheets;
    this.scripts = scripts;
  }

  /// The same scripts with a second stylesheet linked after the shared one.
  public PageResources withStylesheet(Asset suffix) {
    return new PageResources(null, List.of(stylesheets.getFirst(), suffix), scripts);
  }

  /// The published resources for `css` and every module in `behaviors`, in order; a repeated
  /// behavior is encoded once. The JSON from which scripts load modules and workers names their
  /// URLs under `basePath`; the paths of files that elements link stay as they are published.
  public static PageResources external(
      String css,
      OutputMode.External output,
      BasePath basePath,
      Collection<PageScript> behaviors,
      Collection<ScriptModule> workers,
      DiagnosticSink reporter) {
    var base = output.assetBase();
    var scripts = new Scripts(basePath);
    for (var module : imported(behaviors)) {
      var files = scripts.publish(base + "/modules", module, module.files());
      scripts.specifiers.put(module, Map.of(module.name(), scripts.entry(module, files)));
    }
    if (!workers.isEmpty()) {
      var path = hashedPath(base + "/scripts", "workers", WorkerGraph.RUNTIME, ".js");
      scripts.vendored.add(Asset.text(path, WorkerGraph.RUNTIME));
      scripts.workerRuntime = basePath.url(path);
      for (var worker : workers) {
        var reachable = new WorkerGraph(worker, reporter).files();
        var files = scripts.publish(base + "/workers", worker, reachable);
        scripts.workerData.put(worker, Json.string(scripts.entry(worker, files)));
        scripts.workerFiles.put(worker, files);
      }
    }
    for (var behavior : behaviors) {
      scripts.modules.computeIfAbsent(behavior, b -> Asset.text(scriptPath(base, b), b.module()));
    }
    return new PageResources(null, List.of(stylesheet(output, css)), scripts);
  }

  /// The resources one page holds itself. Reports a vendored module it cannot embed to `reporter`.
  public static PageResources inline(
      String css,
      Collection<PageScript> behaviors,
      Collection<ScriptModule> workers,
      DiagnosticSink reporter) {
    var scripts = new Scripts(BasePath.NONE);
    if (!workers.isEmpty()) {
      scripts.workerRuntime = Asset.text("/workers.js", WorkerGraph.RUNTIME).dataUrl();
      for (var worker : workers) {
        scripts.workerData.put(worker, new WorkerGraph(worker, reporter).embedded());
      }
    }
    for (var module : imported(behaviors)) {
      scripts.specifiers.put(module, EmbeddedModule.specifiers(module, reporter));
    }
    return new PageResources(css, List.of(), scripts);
  }

  /// The files the pages link: the stylesheets, each module in first-use order, then the files of
  /// each vendored module the scripts import. Inline output links none.
  public List<Asset> assets() {
    var assets = new ArrayList<>(stylesheets);
    assets.addAll(scripts.modules.values());
    assets.addAll(scripts.vendored);
    return assets;
  }

  /// The JSON import map with the vendored modules `behaviors` import, and the worker runtime if
  /// the page has `workers`. Null for a page with neither.
  public @Nullable String importMap(List<PageScript> behaviors, List<ScriptModule> workers) {
    var modules = imported(behaviors);
    if (modules.isEmpty() && workers.isEmpty()) {
      return null;
    }
    var imports = new StringJoiner(",", "{\"imports\":{", "}}");
    if (!workers.isEmpty()) {
      var runtime = Objects.requireNonNull(scripts.workerRuntime);
      imports.add("\"tessera:workers\":" + Json.string(runtime));
    }
    for (var module : modules) {
      Objects.requireNonNull(scripts.specifiers.get(module), module.name())
          .forEach(
              (specifier, url) -> imports.add(Json.string(specifier) + ":" + Json.string(url)));
    }
    return imports.toString();
  }

  public String workerData(ScriptModule worker) {
    return Objects.requireNonNull(scripts.workerData.get(worker), worker.name());
  }

  /// The published files of `workers`, which the output `page` declares. Inline output has none.
  public List<PublishedWorker> workers(@Nullable String page, List<ScriptModule> workers) {
    var published = new ArrayList<PublishedWorker>();
    for (var worker : workers) {
      var files = scripts.workerFiles.get(worker);
      if (files != null) {
        var paths = new LinkedHashMap<String, String>();
        files.forEach((path, file) ->
            paths.put(worker.name() + ":" + path.value().substring(1), file.path().value()));
        var bytes = files.values().stream().mapToLong(Asset::byteLength).sum();
        published.add(new PublishedWorker(page, worker.name(), paths, bytes));
      }
    }
    return published;
  }

  /// External stylesheet URLs in cascade order. Inline output links none.
  public List<String> stylesheets() {
    return stylesheets.stream().map(sheet -> sheet.path().value()).toList();
  }

  public @Nullable String inlineCss() {
    return inlineCss;
  }

  /// The path of `behavior`'s module, which must be one these resources were built with.
  public String moduleHref(PageScript behavior) {
    return Objects.requireNonNull(scripts.modules.get(behavior), behavior.id()).path().value();
  }

  /// Stylesheets have a directory of their own, so one cache rule covers those of all routes even
  /// beside the site's own assets.
  public static Asset stylesheet(OutputMode.External output, String css) {
    return Asset.text(hashedPath(output.assetBase() + "/styles", "main", css, ".css"), css);
  }

  /// The distinct modules `behaviors` import, in first-import order.
  private static Set<ScriptModule> imported(Collection<PageScript> behaviors) {
    var modules = new LinkedHashSet<ScriptModule>();
    behaviors.forEach(script -> modules.addAll(script.imports()));
    return modules;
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

  /// Hashes the whole tree, so a change to a lazy chunk also invalidates its importers.
  private static String directory(String base, String name, List<Asset> files) {
    var hash = Fnv1a64.updateText(Fnv1a64.OFFSET_BASIS, name);
    for (var file : files) {
      hash = Fnv1a64.updateText(hash, file.path().value());
      hash = Fnv1a64.updateText(hash, file.contentType());
      var bytes = file.content();
      hash = Fnv1a64.updateInt(hash, bytes.length);
      for (var value : bytes) {
        hash = Fnv1a64.updateByte(hash, value);
      }
    }
    return base + "/" + Identifiers.sanitize(name) + "-" + Fnv1a64.toBase36Hash(hash);
  }
}
