package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.compiler.SiteArtifacts.HEADERS_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.NOT_FOUND_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SEARCH_INDEX_PATH;
import static dev.nthings.tessera.compiler.SiteArtifacts.SITEMAP_PATH;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.authoring.SourceProvenance;
import dev.nthings.tessera.internal.css.StyleSheet;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/// Site compilation behind [Compiler#compile(SiteDefinition)]: path checks, concurrent page
/// preparation, cross-route validation, stylesheet merge, concurrent painting and artifacts.
final class SiteCompiler {
  private SiteCompiler() {}

  static CompiledSite compile(SiteDefinition site, Theme theme, OutputMode output) {
    var routes = site.routes();

    // Every path but the generated resources is known up front: reject conflicts before rendering.
    var diagnostics = new ArrayList<Diagnostic>();
    var paths = new OutputPaths(diagnostics);
    routes.forEach(paths::page);
    for (var asset : site.assets()) {
      paths.file(asset, "File");
    }
    for (var font : site.fonts()) {
      paths.file(font.file(), "Font file");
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
    var notFound = site.notFoundPage();
    if (notFound != null) {
      paths.reserve(NOT_FOUND_PATH, "Not-found page");
    }
    site.dynamicRoutes().forEach(path -> paths.host(path, OutputPaths.Kind.ENDPOINT));
    site.redirects().keySet().forEach(path -> paths.host(path, OutputPaths.Kind.REDIRECT));
    SiteValidator.validateRedirectTargets(site, paths, diagnostics);
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }

    var speculation = site.linkSpeculation();
    var placements = new ArrayList<Placement>(routes.size() + 1);
    for (var route : routes) {
      var address = address(route, baseUrl);
      var own = route.document().seo().canonicalUrl();
      placements.add(
          new Placement(route, address, own != null ? own : address.absoluteUrl().orElse(null)));
    }
    var addresses = placements.stream().map(Placement::address).toList();
    // The not-found page is prepared, validated and painted as one more page after the routes. The
    // host serves it at any unknown URL, so only its document can give it a canonical URL.
    if (notFound != null) {
      var route = SiteRoute.of(NOT_FOUND_PATH, notFound);
      placements.add(new Placement(route, address(route, baseUrl), notFound.seo().canonicalUrl()));
    }
    var pageRoutes = placements.stream().map(Placement::route).toList();
    var allPages = preparePages(placements, new BundlePublication(output));
    var preparedPages = allPages.subList(0, routes.size());
    var preparedByRoute = new LinkedHashMap<String, PreparedPage>(allPages.size());
    for (var i = 0; i < pageRoutes.size(); i++) {
      preparedByRoute.put(pageRoutes.get(i).path().value(), allPages.get(i));
    }

    // Merge route stylesheets in route order so output is deterministic.
    var sharedStyles = new StyleSheet();
    for (var prepared : allPages) {
      prepared.contributeStylesTo(sharedStyles);
    }
    var css = FontFace.css(site.fonts()) + sharedStyles.render(theme);
    var behaviors = new LinkedHashSet<PageScript>();
    for (var prepared : allPages) {
      behaviors.addAll(prepared.scripts());
    }
    var moduleConflicts = ScriptModules.conflicts(behaviors);
    if (!moduleConflicts.isEmpty()) {
      throw new CompilationException(moduleConflicts);
    }
    // One stylesheet and one file per distinct module, hashed and encoded once for every page.
    var resources = new HtmlWriter.Resources(css, output, behaviors);
    var externalRules =
        output instanceof OutputMode.External(var externalBase)
                && allPages.stream().anyMatch(page -> page.bundleBootstrap() != null)
            ? speculation.externalRules(externalBase)
            : null;
    // Content-hashed resources the pages link, each published once.
    var linked = new ArrayList<>(resources.assets());
    allPages.forEach(page -> linked.addAll(page.bundleAssets()));
    if (externalRules != null) {
      linked.add(externalRules);
    }
    var hashedFiles = new LinkedHashSet<String>();
    for (var asset : linked) {
      paths.generated(asset);
      hashedFiles.add(asset.path().value());
    }
    SiteValidator.validateSiteLinks(site, preparedByRoute, paths, diagnostics);
    if (notFound != null) {
      SiteValidator.validateNotFoundLinks(allPages.getLast(), diagnostics);
    }
    SiteValidator.validateViewTransitions(preparedByRoute, diagnostics);
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }

    var preloads = site.fonts().stream().filter(FontFace::preloaded).toList();
    var emitted =
        parallelMap(
            IntStream.range(0, pageRoutes.size()).boxed().toList(),
            i -> {
              var page = allPages.get(i);
              return PageCompiler.emit(
                  page,
                  resources,
                  preloads,
                  page.responseHeaders(output, resources).isEmpty()
                      ? speculation.inlineRules()
                      : null);
            });
    var pages = new LinkedHashMap<String, String>(routes.size());
    for (var i = 0; i < routes.size(); i++) {
      pages.put(routes.get(i).path().value(), emitted.get(i));
    }
    var files = new LinkedHashMap<>(paths.files());
    if (baseUrl != null) {
      files.put(
          SITEMAP_PATH,
          Asset.text(SITEMAP_PATH, SiteArtifacts.generateSitemapXml(preparedPages, addresses)));
    }
    files.put(
        SEARCH_INDEX_PATH,
        Asset.text(
            SEARCH_INDEX_PATH, SiteArtifacts.generateSearchIndexJson(routes, preparedPages)));
    var pageHeaders = new LinkedHashMap<String, Map<String, String>>();
    var ruleHeaders = new LinkedHashMap<String, Map<String, String>>();
    preparedByRoute.forEach((route, page) -> {
      var headers = page.responseHeaders(output, resources);
      if (!headers.isEmpty()) {
        var published = new LinkedHashMap<>(headers);
        if (externalRules != null) {
          published.put("Speculation-Rules", '"' + externalRules.path().value() + '"');
        }
        pageHeaders.put(route, published);
        // The host serves the not-found page at unknown URLs, where no path rule can reach it.
        if (!route.equals(NOT_FOUND_PATH)) {
          ruleHeaders.put(
              Objects.requireNonNull(SiteRoute.documentUriFor(route).getPath()), published);
        }
      }
    });
    // A wildcard immutable rule must never cover a page, endpoint, redirect or other file.
    files.put(
        HEADERS_PATH,
        new Asset(
            OutputPath.of(HEADERS_PATH),
            "text/plain; charset=utf-8",
            SiteArtifacts.generateHeadersFile(
                    site.headers(), hashedFiles, paths.claimed(), ruleHeaders)
                .getBytes(StandardCharsets.UTF_8)));
    return new CompiledSite(
        pages,
        notFound != null ? emitted.getLast() : null,
        css,
        files,
        pageHeaders,
        site.headers(),
        redirects(site));
  }

  private sealed interface Preparation permits Prepared, Failed {}

  private record Prepared(PreparedPage page) implements Preparation {}

  private record Failed(List<Diagnostic> diagnostics) implements Preparation {}

  /// Where a page is published and the canonical URL it declares.
  private record Placement(SiteRoute route, PageAddress address, @Nullable URI canonicalUrl) {}

  private static List<PreparedPage> preparePages(
      List<Placement> placements, BundlePublication bundles) {
    List<Preparation> preparations =
        parallelMap(
            placements,
            placement -> {
              var route = placement.route();
              try {
                return new Prepared(
                    PageCompiler.prepare(
                        route.document(), placement.address(), placement.canonicalUrl(), bundles));
              } catch (CompilationException failure) {
                return new Failed(
                    failure.diagnostics().stream()
                        .map(d -> CompilationState.atRoute(d, route.path().value()))
                        .toList());
              }
            });
    var pages = new ArrayList<PreparedPage>(preparations.size());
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

  private static Map<String, String> redirects(SiteDefinition site) {
    var redirects = new LinkedHashMap<String, String>();
    site.redirects().forEach((from, to) -> redirects.put(from.value(), to.value()));
    return redirects;
  }

  /// Where `route` is published, absolute under `baseUrl` when the site has one.
  private static PageAddress address(SiteRoute route, @Nullable URI baseUrl) {
    var address = PageAddress.of(route.path().value());
    return baseUrl != null ? address.withBaseUrl(baseUrl) : address;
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
