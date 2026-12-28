package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.compiler.SiteArtifacts.HEADERS_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.NOT_FOUND_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SEARCH_INDEX_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SITEMAP_PATH;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;

/// Site compilation behind [Compiler#compile(SiteDefinition)]: path checks, concurrent page
/// preparation, cross-route validation, stylesheet merge, concurrent painting and artifacts.
final class SiteCompiler {
  private SiteCompiler() {}

  static CompiledSite compile(
      SiteDefinition site, Theme theme, ScopeBlock documentStyles, OutputMode.External output) {
    // Every path but the generated resources is known up front: reject conflicts before rendering.
    var diagnostics = new ArrayList<Diagnostic>();
    var paths = new OutputPaths(diagnostics);
    site.routes().forEach(paths::page);
    for (var asset : site.assets()) {
      paths.file(asset, "File");
    }
    for (var font : site.fonts()) {
      paths.file(font.file(), "Font file");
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
      paths.file(Asset.text(SiteArtifacts.REDIRECTS_PATH, rules.toString()), "Redirect rules");
    }
    paths.reserve(SEARCH_INDEX_PATH, "Generated file");
    paths.reserve(HEADERS_PATH, "Generated file");
    if (baseUrl != null) {
      paths.reserve(SITEMAP_PATH, "Generated file");
    }
    site.dynamicRoutes().forEach(path -> paths.host(path, "Dynamic route"));
    site.redirects().keySet().forEach(path -> paths.host(path, "Redirect"));
    SiteValidator.validateRedirectTargets(site, paths, diagnostics);
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }

    var pages = preparePages(site, new BundlePublication(output));

    // Merge route stylesheets in route order so output is deterministic.
    var sharedStyles = new StyleSheet();
    sharedStyles.registerDocument(documentStyles, Compiler::requireContrast);
    var documentImages = sharedStyles.imageUrls().keySet();
    var behaviors = new LinkedHashSet<PageScript>();
    for (var page : pages) {
      sharedStyles.mergeFrom(page.prepared().styles());
      behaviors.addAll(page.prepared().scripts());
    }
    var css = FontFace.css(site.fonts()) + sharedStyles.render(theme);
    // One stylesheet and one file per distinct module, hashed and encoded once for every page.
    var resources = HtmlWriter.Resources.external(css, output, behaviors);
    // A page with a bundle has a policy that allows no inline rules, so a header names them.
    var speculationRules = site.linkSpeculation().rules(site);
    var externalRules =
        speculationRules != null
                && pages.stream().anyMatch(page -> page.prepared().bundleBootstrap() != null)
            ? LinkSpeculation.asset(speculationRules, output.assetBase())
            : null;
    // Content-hashed resources the pages link, each published once.
    var linked = new ArrayList<>(resources.assets());
    pages.forEach(page -> linked.addAll(page.prepared().bundleAssets()));
    if (externalRules != null) {
      linked.add(externalRules);
    }
    var hashedFiles = new LinkedHashSet<String>();
    for (var asset : linked) {
      paths.generated(asset);
      hashedFiles.add(asset.path().value());
    }
    SiteValidator.validateLinks(site, pages, paths, diagnostics);
    SiteValidator.validateStyleImages(site, documentImages, pages, paths, diagnostics);
    SiteValidator.validateViewTransitions(pages, diagnostics);
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }

    var preloads = site.fonts().stream().filter(FontFace::preloaded).toList();
    var emitted =
        parallelMap(
            pages,
            page ->
                HtmlWriter.emit(
                    page.prepared(),
                    resources,
                    icon,
                    preloads,
                    page.prepared().bundleBootstrap() == null ? speculationRules : null));
    var html = new LinkedHashMap<String, String>();
    var headers = new LinkedHashMap<String, Map<String, String>>();
    for (var i = 0; i < pages.size(); i++) {
      var page = pages.get(i);
      html.put(page.path(), emitted.get(i));
      var own = new LinkedHashMap<>(page.prepared().responseHeaders(output, resources));
      if (!own.isEmpty()) {
        if (externalRules != null) {
          own.put("Speculation-Rules", '"' + externalRules.path().value() + '"');
        }
        headers.put(page.path(), Collections.unmodifiableMap(own));
      }
    }
    var files = paths.files();
    if (baseUrl != null) {
      files.put(SITEMAP_PATH, Asset.text(SITEMAP_PATH, SiteArtifacts.generateSitemapXml(pages)));
    }
    var searchEntries =
        parallelMap(
            pages.stream().filter(page -> page.route().search().included()).toList(),
            SiteArtifacts::searchEntry);
    files.put(
        SEARCH_INDEX_PATH,
        Asset.text(SEARCH_INDEX_PATH, "[\n" + String.join(",\n", searchEntries) + "\n]\n"));
    // A wildcard immutable rule must never cover a page, endpoint, redirect or other file.
    files.put(
        HEADERS_PATH,
        new Asset(
            OutputPath.of(HEADERS_PATH),
            "text/plain; charset=utf-8",
            SiteArtifacts.generateHeadersFile(site.headers(), hashedFiles, paths.claimed(), headers)
                .getBytes(StandardCharsets.UTF_8)));
    return new CompiledSite(html, css, files, headers, site.headers(), site.redirects());
  }

  private sealed interface Preparation permits Prepared, Failed {}

  private record Prepared(SitePage page) implements Preparation {}

  private record Failed(List<Diagnostic> diagnostics) implements Preparation {}

  private static List<SitePage> preparePages(SiteDefinition site, BundlePublication bundles) {
    var baseUrl = site.baseUrl();
    List<Preparation> preparations =
        parallelMap(
            site.routes(),
            route -> {
              var address =
                  baseUrl == null ? route.address() : route.address().withBaseUrl(baseUrl);
              var canonicalUrl = route.document().seo().canonicalUrl();
              // The host serves the not-found page at any unknown URL, so only its document can
              // give it a canonical URL.
              if (canonicalUrl == null && !route.path().value().equals(NOT_FOUND_PATH)) {
                canonicalUrl = address.absoluteUrl().orElse(null);
              }
              try {
                return new Prepared(
                    new SitePage(
                        route,
                        address,
                        PageCompiler.prepare(route.document(), address, canonicalUrl, bundles)));
              } catch (CompilationException failure) {
                return new Failed(failure.diagnostics());
              }
            });
    var pages = new ArrayList<SitePage>(preparations.size());
    var diagnostics = new ArrayList<Diagnostic>();
    for (var preparation : preparations) {
      switch (preparation) {
        case Prepared(var page) -> pages.add(page);
        case Failed(var errors) -> diagnostics.addAll(errors);
      }
    }
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }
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
