package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.CssUrls;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.page.CompilationSettings;
import dev.nthings.tessera.internal.page.HtmlWriter;
import dev.nthings.tessera.internal.page.PageCompiler;
import dev.nthings.tessera.internal.page.SiteHead;
import dev.nthings.tessera.internal.page.WarningPolicy;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.FontRules;
import dev.nthings.tessera.internal.resource.OutputPaths;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/// Site compilation behind `Compiler.compile(SiteDefinition)`. One instance compiles one site in
/// phases: claim the known paths, prepare the pages concurrently, resolve what they share, validate
/// across routes, write the pages concurrently, then add the generated files. Each phase reports
/// into the same diagnostics, and an error ends the compilation before the next output.
public final class SiteCompiler {
  private final SiteDefinition site;
  private final CompilationSettings settings;
  private final OutputMode.External output;
  private final BasePath basePath;
  private final AuthorPolicy policy;
  private final List<Diagnostic> diagnostics = new ArrayList<>();
  private final OutputPaths paths = new OutputPaths(diagnostics);

  private SiteCompiler(
      SiteDefinition site, CompilationSettings settings, OutputMode.External output) {
    this.site = site;
    this.settings = settings;
    this.output = output;
    this.basePath = BasePath.of(site.baseUrl());
    this.policy = AuthorPolicy.of(site.headers());
  }

  /// Compiles `site` and reports the style declarations of the `traced` routes, whose pages are
  /// laid out on the calling thread, which holds the declaration history. The pages of a site share
  /// their files, so the output must be external; throws IllegalStateException for inline output.
  public static SiteCompilation compile(
      SiteDefinition site, CompilationSettings settings, Predicate<SiteRoute> traced) {
    if (!(settings.output() instanceof OutputMode.External output)) {
      throw new IllegalStateException(
          "Inline output holds one standalone page: compile a site with"
              + " OutputMode.external(assetBase)");
    }
    return new SiteCompiler(site, settings, output).compile(traced);
  }

  private SiteCompilation compile(Predicate<SiteRoute> traced) {
    claimPaths();
    var pages = preparePages(traced);

    var styles = new StyleSheet();
    settings.addDocumentStyles(styles, diagnostics);
    var reports = styleReports(pages, traced, styles);
    var documentImages = new LinkedHashSet<>(styles.imageUrls().keySet());
    documentImages.addAll(StyleSheet.imageUrls(settings.theme()));
    // In route order, so the output is deterministic.
    pages.forEach(page -> styles.mergeFrom(page.prepared().styles()));

    var resources = resources(pages, styles);
    var speculation = SpeculationRules.of(site, pages, output.assetBase(), basePath);
    var hashedFiles = claimGenerated(pages, resources, speculation);
    SiteValidator.validateLinks(site, pages, paths, diagnostics);
    SiteValidator.validateStyleImages(documentImages, pages, paths, diagnostics);
    SiteValidator.validateViewTransitions(pages, diagnostics);
    policy.validate(pages, diagnostics);
    WarningPolicy.requireNoErrors(diagnostics);

    return new SiteCompilation(write(pages, resources, speculation, hashedFiles), reports);
  }

  /// Claims every path but those of the generated resources, which only the pages decide, so
  /// conflicts are rejected before rendering.
  private void claimPaths() {
    site.routes().forEach(route -> paths.page(route.address(), route.document().title()));
    site.assets().forEach(asset -> paths.file(asset, "File"));
    for (var font : site.fonts()) {
      font.files().forEach(file -> paths.file(file, "Font file"));
    }
    var icon = site.icon();
    if (icon != null) {
      paths.file(icon, "Icon");
    }
    if (!site.redirects().isEmpty()) {
      var rules = SiteArtifacts.generateRedirectsFile(site.redirects(), basePath);
      paths.file(Asset.text(CompiledSite.REDIRECTS_PATH, rules), "Redirect rules");
    }
    paths.reserve(CompiledSite.MARKER_PATH, "Publication marker");
    paths.reserve(CompiledSite.SEARCH_INDEX_PATH, "Generated file");
    paths.reserve(CompiledSite.HEADERS_PATH, "Generated file");
    if (site.baseUrl() != null) {
      paths.reserve(CompiledSite.SITEMAP_PATH, "Generated file");
    }
    site.dynamicRoutes().forEach(path -> paths.host(path, "Dynamic route"));
    site.redirects().keySet().forEach(path -> paths.host(path, "Redirect"));
    SiteValidator.validateRedirectTargets(site, paths, diagnostics);
    WarningPolicy.requireNoErrors(diagnostics);
  }

  /// The style declarations of each traced page over the `document` styles, by route path.
  private Map<String, StyleReport> styleReports(
      List<SitePage> pages, Predicate<SiteRoute> traced, StyleSheet document) {
    var reports = new LinkedHashMap<String, StyleReport>();
    for (var page : pages) {
      if (traced.test(page.route())) {
        var local = new StyleSheet();
        local.mergeFrom(document);
        local.mergeFrom(page.prepared().styles());
        reports.put(page.path(), local.report(settings.theme(), page.prepared().warnings()));
      }
    }
    return reports;
  }

  /// Claims the content-hashed files the pages link, each published once, and returns their paths.
  private Set<String> claimGenerated(
      List<SitePage> pages, SiteResources resources, SpeculationRules speculation) {
    var linked = new ArrayList<>(resources.assets());
    pages.forEach(page -> linked.addAll(page.prepared().mounts().generated()));
    if (speculation.file() != null) {
      linked.add(speculation.file());
    }
    var hashedFiles = new LinkedHashSet<String>();
    for (var asset : linked) {
      paths.file(asset, "Generated file");
      hashedFiles.add(asset.path().value());
    }
    return hashedFiles;
  }

  /// Writes the pages, then the files that describe them.
  private CompiledSite write(
      List<SitePage> pages,
      SiteResources resources,
      SpeculationRules speculation,
      Set<String> hashedFiles) {
    var preloads = FontRules.preloads(site.fonts());
    var written =
        parallelMap(
            pages,
            page ->
                HtmlWriter.emit(
                    page.prepared(),
                    resources.forPage(page),
                    new SiteHead(basePath, site.icon(), preloads, speculation.inline(page))));
    var html = new LinkedHashMap<String, String>();
    var stylesheets = new LinkedHashMap<String, List<String>>();
    var headers = new LinkedHashMap<String, Map<String, String>>();
    for (var i = 0; i < pages.size(); i++) {
      var page = pages.get(i);
      html.put(page.path(), written.get(i).html());
      stylesheets.put(page.path(), resources.forPage(page).stylesheets());
      var own = policy.replaceIn(speculation.headers(written.get(i).headers()));
      if (!own.isEmpty()) {
        headers.put(page.path(), own);
      }
    }
    addMetadata(pages, headers, hashedFiles);
    return new CompiledSite(
        basePath.value(),
        html,
        stylesheets,
        paths.files(),
        headers,
        site.headers(),
        site.redirects(),
        pages.stream().flatMap(page -> page.prepared().bundles().stream()).toList(),
        pages.stream()
            .map(SitePage::prepared)
            .flatMap(page -> resources.common().workers(page.file(), page.workers()).stream())
            .toList(),
        written.stream().flatMap(page -> page.embedded().stream()).toList(),
        diagnostics);
  }

  /// Fills the reserved sitemap, search index and header rules.
  private void addMetadata(
      List<SitePage> pages, Map<String, Map<String, String>> headers, Set<String> hashedFiles) {
    if (site.baseUrl() != null) {
      paths.fill(Asset.text(CompiledSite.SITEMAP_PATH, SiteArtifacts.generateSitemapXml(pages)));
    }
    var searchEntries =
        parallelMap(
            pages.stream().filter(page -> page.route().search().included()).toList(),
            page -> SiteArtifacts.searchEntry(page, basePath));
    paths.fill(
        Asset.text(
            CompiledSite.SEARCH_INDEX_PATH, "[\n" + String.join(",\n", searchEntries) + "\n]\n"));
    // A wildcard immutable rule must never cover a page, endpoint, redirect or other file.
    paths.fill(
        Asset.text(
            CompiledSite.HEADERS_PATH,
            SiteArtifacts.generateHeadersFile(
                site.headers(), hashedFiles, paths.claimed(), headers)));
  }

  private record SiteResources(
      PageResources common, Map<String, PageResources> routes, List<Asset> assets) {
    PageResources forPage(SitePage page) {
      return routes.getOrDefault(page.path(), common);
    }
  }

  /// The files the pages share, and claims those their applications load on activation. Hashes and
  /// encodes each distinct stylesheet once, even for many pages with the same template.
  private SiteResources resources(List<SitePage> pages, StyleSheet styles) {
    var scripts = new LinkedHashSet<PageScript>();
    var workers = new LinkedHashSet<ScriptModule>();
    for (var page : pages) {
      var prepared = page.prepared();
      prepared.mounts().dependencies().forEach(file -> paths.file(file, "Activation dependency"));
      scripts.addAll(prepared.scripts());
      workers.addAll(prepared.workers());
    }
    DiagnosticSink report =
        (location, rule, message, fix) ->
            diagnostics.add(Diagnostic.error(rule, message, fix, location, null));
    var theme = settings.theme();
    var faces = FontRules.css(site.fonts(), file -> basePath.url(file.url()));
    if (output.stylesheets() == OutputMode.Stylesheets.SHARED) {
      var css = faces + CssUrls.publish(styles.render(theme), basePath);
      var common = PageResources.external(css, output, basePath, scripts, workers, report);
      return new SiteResources(common, Map.of(), common.assets());
    }
    var split = styles.split(theme, pages.stream().map(p -> p.prepared().styles()).toList());
    var shared = faces + CssUrls.publish(split.shared(), basePath);
    var common = PageResources.external(shared, output, basePath, scripts, workers, report);
    var assets = new ArrayList<>(common.assets());
    var routes = new LinkedHashMap<String, PageResources>();
    var variants = new LinkedHashMap<String, PageResources>();
    for (var i = 0; i < pages.size(); i++) {
      var suffix = CssUrls.publish(split.routes().get(i), basePath);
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

  /// The page with its warnings, or no page with the errors that prevent it.
  private record Preparation(@Nullable SitePage page, List<Diagnostic> diagnostics) {}

  private List<SitePage> preparePages(Predicate<SiteRoute> tracedRoutes) {
    var bundles = new BundlePublication(output, basePath, settings.sources());
    var baseUrl = site.baseUrl();
    Function<SiteRoute, Preparation> prepare =
        route -> {
          var address = baseUrl == null ? route.address() : route.address().withBaseUrl(baseUrl);
          var canonicalUrl = route.document().seo().canonicalUrl();
          // The host serves the not-found page at any unknown URL, so only its document can
          // give it a canonical URL.
          if (canonicalUrl == null && !route.path().equals(SiteRoute.NOT_FOUND_PATH)) {
            canonicalUrl = address.absoluteUrl().orElse(null);
          }
          try {
            var prepared =
                PageCompiler.prepare(route.document(), address, canonicalUrl, settings, bundles);
            return new Preparation(new SitePage(route, address, prepared), prepared.warnings());
          } catch (CompilationException failure) {
            return new Preparation(null, failure.diagnostics());
          }
        };
    // The declaration history belongs to the authoring thread. Prepare traced pages there.
    // Untraced routes retain the concurrent path and never share mutable history.
    var traced = new HashMap<SiteRoute, Preparation>();
    for (var route : site.routes()) {
      if (tracedRoutes.test(route)) {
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
      diagnostics.addAll(preparation.diagnostics());
      if (preparation.page() != null) {
        pages.add(preparation.page());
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
