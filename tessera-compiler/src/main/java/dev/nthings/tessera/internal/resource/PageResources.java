package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The stylesheet and modules shared by the pages of one compilation, hashed and encoded once.
/// Under external output each file is an [Asset] at a content-hashed path, which every page painted
/// with these resources links; under inline output the page holds them.
public final class PageResources {
  private final String css;
  // Null for inline output.
  private final @Nullable Asset stylesheet;
  private final Map<PageScript, Asset> modules = new LinkedHashMap<>();

  /// The import map entries of each vendored module.
  private final Map<ScriptModule, Map<String, String>> specifiers = new LinkedHashMap<>();

  private final List<Asset> vendored = new ArrayList<>();

  private PageResources(String css, @Nullable Asset stylesheet) {
    this.css = css;
    this.stylesheet = stylesheet;
  }

  /// The published resources for `css` and every module in `behaviors`, in order; a repeated
  /// behavior is encoded once.
  public static PageResources external(
      String css, OutputMode.External output, Collection<PageScript> behaviors) {
    var base = output.assetBase();
    var resources = new PageResources(css, Asset.text(stylesheetPath(base, css), css));
    for (var module : ScriptModules.imported(behaviors)) {
      var directory = ScriptModules.directory(base, module);
      resources.specifiers.put(module, Map.of(module.name(), directory + module.entry()));
      for (var file : module.files()) {
        resources.vendored.add(
            new Asset(OutputPath.of(directory + file.path()), file.contentType(), file.content()));
      }
    }
    for (var behavior : behaviors) {
      resources.modules.computeIfAbsent(behavior, b -> Asset.text(scriptPath(base, b), b.module()));
    }
    return resources;
  }

  /// The resources one page holds itself. Reports a vendored module it cannot embed to `reporter`.
  public static PageResources inline(
      String css, Collection<PageScript> behaviors, DiagnosticSink reporter) {
    var resources = new PageResources(css, null);
    for (var module : ScriptModules.imported(behaviors)) {
      resources.specifiers.put(module, EmbeddedModule.specifiers(module, reporter));
    }
    return resources;
  }

  /// The files the pages link: the stylesheet, each module in first-use order, then the files of
  /// each vendored module the scripts import. Inline output links none.
  public List<Asset> assets() {
    var assets = new ArrayList<Asset>(modules.size() + vendored.size() + 1);
    var linked = stylesheet;
    if (linked != null) {
      assets.add(linked);
      assets.addAll(modules.values());
    }
    assets.addAll(vendored);
    return assets;
  }

  /// The import map resolving the vendored modules `behaviors` import, or null for none.
  public @Nullable String importMap(List<PageScript> behaviors) {
    return ScriptModules.importMap(behaviors, specifiers);
  }

  /// The stylesheet file the pages link, or null for inline output.
  public @Nullable Asset stylesheet() {
    return stylesheet;
  }

  public String css() {
    return css;
  }

  /// The path of `behavior`'s module, which must be one these resources were built with.
  public String moduleHref(PageScript behavior) {
    return Objects.requireNonNull(modules.get(behavior), behavior.id()).path().value();
  }

  private static String stylesheetPath(String base, String css) {
    return hashedPath(base, "styles", css, ".css");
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
