package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.page.CompilationSettings;
import dev.nthings.tessera.internal.page.HtmlWriter;
import dev.nthings.tessera.internal.page.PageCompiler;
import dev.nthings.tessera.internal.page.SizeMeter;
import dev.nthings.tessera.internal.page.WarningPolicy;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.OutputPaths;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.FontFace;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

/// Site compilation behind `Compiler.compile(SiteDefinition)`: path checks, concurrent page
/// preparation, cross-route validation, stylesheet merge, concurrent painting and artifacts.
public final class SiteCompiler {
  private SiteCompiler() {}

  /// Compiles `site` and records the requested `evidence`. The pages of a site share their files,
  /// so the output must be external; throws IllegalStateException for inline output.
  public static SiteCompilation compile(
      SiteDefinition site, CompilationSettings settings, Evidence evidence) {
    if (!(settings.output() instanceof OutputMode.External output)) {
      throw new IllegalStateException(
          "Inline output holds one standalone page: compile a site with"
              + " OutputMode.external(assetBase)");
    }
    var theme = settings.theme();
    // Every path but the generated resources is known up front: reject conflicts before rendering.
    var diagnostics = new ArrayList<Diagnostic>();
    var paths = new OutputPaths(diagnostics);
    site.routes().forEach(paths::page);
    for (var asset : site.assets()) {
      paths.file(asset, "File");
    }
    for (var font : site.fonts()) {
      font.files().forEach(file -> paths.file(file, "Font file"));
    }
    var icon = site.icon();
    if (icon != null) {
      paths.file(icon, "Icon");
    }
    var baseUrl = site.baseUrl();
    if (!site.redirects().isEmpty()) {
      var rules = new StringBuilder();
      site.redirects()
          .forEach((from, to) -> rules.append(from).append(' ').append(to).append(" 301\n"));
      paths.file(Asset.text(CompiledSite.REDIRECTS_PATH, rules.toString()), "Redirect rules");
    }
    paths.reserve(CompiledSite.SEARCH_INDEX_PATH, "Generated file");
    paths.reserve(CompiledSite.HEADERS_PATH, "Generated file");
    if (baseUrl != null) {
      paths.reserve(CompiledSite.SITEMAP_PATH, "Generated file");
    }
    site.dynamicRoutes().forEach(path -> paths.host(path, "Dynamic route"));
    site.redirects().keySet().forEach(path -> paths.host(path, "Redirect"));
    SiteValidator.validateRedirectTargets(site, paths, diagnostics);
    WarningPolicy.requireNoErrors(diagnostics);

    var pages =
        preparePages(
            site,
            new BundlePublication(output, settings.sources()),
            settings.warnings(),
            evidence,
            diagnostics);

    // Merge route stylesheets in route order so output is deterministic.
    var sharedStyles = new StyleSheet();
    sharedStyles.registerDocument(
        settings.documentStyles(), nested -> diagnostics.addAll(ThemeContrast.check(nested)));
    var reports = new LinkedHashMap<String, StyleReport>();
    for (var page : pages) {
      if (evidence.traced().test(page.route())) {
        var local = new StyleSheet();
        local.mergeFrom(sharedStyles);
        local.mergeFrom(page.prepared().styles());
        reports.put(page.path(), local.report(theme, page.prepared().warnings()));
      }
    }
    var documentImages = sharedStyles.imageUrls().keySet();
    var behaviors = new LinkedHashSet<PageScript>();
    var workers = new LinkedHashSet<ScriptModule>();
    for (var page : pages) {
      sharedStyles.mergeFrom(page.prepared().styles());
      page.prepared().dependencies().forEach(file -> paths.file(file, "Activation dependency"));
      behaviors.addAll(page.prepared().scripts());
      workers.addAll(page.prepared().workers());
    }
    var resources =
        resources(
            pages,
            sharedStyles,
            theme,
            site.fonts(),
            output,
            behaviors,
            workers,
            (location, rule, message, fix) ->
                diagnostics.add(Diagnostic.error(rule, message, fix, location, null)));
    // A page with a bundle has a policy that allows no inline rules, so a header names them.
    var speculationRules = SpeculationRules.of(site);
    var externalRules =
        speculationRules != null
                && pages.stream().anyMatch(page -> page.prepared().bundleBootstrap() != null)
            ? SpeculationRules.asset(speculationRules, output.assetBase())
            : null;
    // Content-hashed resources the pages link, each published once.
    var linked = new ArrayList<>(resources.assets());
    pages.forEach(page -> linked.addAll(page.prepared().bundleAssets()));
    if (externalRules != null) {
      linked.add(externalRules);
    }
    var hashedFiles = new LinkedHashSet<String>();
    for (var asset : linked) {
      paths.file(asset, "Generated file");
      hashedFiles.add(asset.path().value());
    }
    for (var page : pages) {
      PageCompiler.checkColorSchemeToggle(theme, page.prepared(), diagnostics);
    }
    SiteValidator.validateLinks(site, pages, paths, diagnostics);
    SiteValidator.validateStyleImages(site, documentImages, pages, paths, diagnostics);
    SiteValidator.validateViewTransitions(pages, diagnostics);
    WarningPolicy.requireNoErrors(diagnostics);

    var preloads = FontRules.preloads(site.fonts());
    var emitted =
        parallelMap(
            pages,
            page ->
                HtmlWriter.emit(
                    page.prepared(),
                    resources.forPage(page),
                    icon,
                    preloads,
                    page.prepared().bundleBootstrap() == null ? speculationRules : null));
    var sizes = evidence.sizes() ? new SizeMeter() : null;
    var html = new LinkedHashMap<String, String>();
    var stylesheets = new LinkedHashMap<String, List<String>>();
    var headers = new LinkedHashMap<String, Map<String, String>>();
    for (var i = 0; i < pages.size(); i++) {
      var page = pages.get(i);
      html.put(page.path(), emitted.get(i));
      if (sizes != null) {
        sizes.add(page.prepared(), emitted.get(i));
      }
      var route = resources.forPage(page);
      stylesheets.put(page.path(), route.stylesheets());
      var own = page.prepared().responseHeaders(output, route);
      if (!own.isEmpty()) {
        if (externalRules != null) {
          own = new LinkedHashMap<>(own);
          own.put("Speculation-Rules", '"' + externalRules.path().value() + '"');
        }
        headers.put(page.path(), own);
      }
    }
    var files = paths.files();
    if (baseUrl != null) {
      files.put(
          CompiledSite.SITEMAP_PATH,
          Asset.text(CompiledSite.SITEMAP_PATH, SiteArtifacts.generateSitemapXml(pages)));
    }
    var searchEntries =
        parallelMap(
            pages.stream().filter(page -> page.route().search().included()).toList(),
            SiteArtifacts::searchEntry);
    files.put(
        CompiledSite.SEARCH_INDEX_PATH,
        Asset.text(
            CompiledSite.SEARCH_INDEX_PATH, "[\n" + String.join(",\n", searchEntries) + "\n]\n"));
    // A wildcard immutable rule must never cover a page, endpoint, redirect or other file.
    files.put(
        CompiledSite.HEADERS_PATH,
        new Asset(
            OutputPath.of(CompiledSite.HEADERS_PATH),
            "text/plain; charset=utf-8",
            SiteArtifacts.generateHeadersFile(site.headers(), hashedFiles, paths.claimed(), headers)
                .getBytes(StandardCharsets.UTF_8)));
    var compiled =
        new CompiledSite(
            html,
            stylesheets,
            files,
            headers,
            site.headers(),
            site.redirects(),
            pages.stream().flatMap(page -> page.prepared().bundles().stream()).toList(),
            diagnostics);
    return new SiteCompilation(
        compiled,
        reports,
        sizes == null ? Optional.empty() : Optional.of(sizes.report(compiled.assets().values())));
  }

  private record SiteResources(
      PageResources common, Map<String, PageResources> routes, List<Asset> assets) {
    PageResources forPage(SitePage page) {
      return routes.getOrDefault(page.path(), common);
    }
  }

  /// Hash and encode each distinct stylesheet once, even for many pages with the same template.
  private static SiteResources resources(
      List<SitePage> pages,
      StyleSheet styles,
      Theme theme,
      List<FontFace> fonts,
      OutputMode.External output,
      Collection<PageScript> scripts,
      Collection<ScriptModule> workers,
      DiagnosticSink report) {
    var faces = FontRules.css(fonts);
    if (output.stylesheets() == OutputMode.Stylesheets.SHARED) {
      var common =
          PageResources.external(faces + styles.render(theme), output, scripts, workers, report);
      return new SiteResources(common, Map.of(), common.assets());
    }
    var split = styles.split(theme, pages.stream().map(p -> p.prepared().styles()).toList());
    var common = PageResources.external(faces + split.shared(), output, scripts, workers, report);
    var assets = new ArrayList<>(common.assets());
    var routes = new LinkedHashMap<String, PageResources>();
    var variants = new LinkedHashMap<String, PageResources>();
    for (var i = 0; i < pages.size(); i++) {
      var suffix = split.routes().get(i);
      if (!suffix.isEmpty()) {
        var route =
            variants.computeIfAbsent(
                suffix,
                text -> {
                  var file = PageResources.stylesheet(output, text);
                  assets.add(file);
                  return common.withStylesheet(file);
                });
        routes.put(pages.get(i).path(), route);
      }
    }
    return new SiteResources(common, routes, assets);
  }

  private sealed interface Preparation permits Prepared, Failed {}

  private record Prepared(SitePage page) implements Preparation {}

  private record Failed(List<Diagnostic> diagnostics) implements Preparation {}

  private static List<SitePage> preparePages(
      SiteDefinition site,
      BundlePublication bundles,
      WarningPolicy warnings,
      Evidence evidence,
      List<Diagnostic> diagnostics) {
    var baseUrl = site.baseUrl();
    Function<SiteRoute, Preparation> prepare =
        route -> {
          var address = baseUrl == null ? route.address() : route.address().withBaseUrl(baseUrl);
          var canonicalUrl = route.document().seo().canonicalUrl();
          // The host serves the not-found page at any unknown URL, so only its document can
          // give it a canonical URL.
          if (canonicalUrl == null && !route.path().value().equals(SiteRoute.NOT_FOUND_PATH)) {
            canonicalUrl = address.absoluteUrl().orElse(null);
          }
          try {
            return new Prepared(
                new SitePage(
                    route,
                    address,
                    PageCompiler.prepare(
                        route.document(),
                        address,
                        canonicalUrl,
                        bundles,
                        warnings,
                        evidence.sizes())));
          } catch (CompilationException failure) {
            return new Failed(failure.diagnostics());
          }
        };
    // The declaration history belongs to the authoring thread. Prepare traced pages there.
    // Untraced routes retain the concurrent path and never share mutable history.
    var traced = new HashMap<SiteRoute, Preparation>();
    for (var route : site.routes()) {
      if (evidence.traced().test(route)) {
        traced.put(route, prepare.apply(route));
      }
    }
    var preparations =
        parallelMap(
            site.routes(),
            route -> {
              var ready = traced.get(route);
              return ready == null ? prepare.apply(route) : ready;
            });
    var pages = new ArrayList<SitePage>(preparations.size());
    for (var preparation : preparations) {
      switch (preparation) {
        case Prepared(var page) -> {
          pages.add(page);
          diagnostics.addAll(page.prepared().warnings());
        }
        case Failed(var errors) -> diagnostics.addAll(errors);
      }
    }
    WarningPolicy.requireNoErrors(diagnostics);
    return pages;
  }

  /// Applies `fn` to every input on virtual threads, returning results in input order.
  private static <T, R> List<R> parallelMap(List<T> inputs, Function<T, R> fn) {
    var capture = SourceProvenance.current();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      var futures = new ArrayList<Future<R>>(inputs.size());
      for (var input : inputs) {
        futures.add(executor.submit(() -> SourceProvenance.with(capture, () -> fn.apply(input))));
      }
      var results = new ArrayList<R>(futures.size());
      for (var future : futures) {
        results.add(future.get());
      }
      return results;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Site compilation interrupted", e);
    } catch (ExecutionException e) {
      switch (e.getCause()) {
        case RuntimeException unchecked -> throw unchecked;
        case Error error -> throw error;
        case null, default -> {}
      }
      throw new IllegalStateException("Site compilation failed", e.getCause());
    }
  }
}
