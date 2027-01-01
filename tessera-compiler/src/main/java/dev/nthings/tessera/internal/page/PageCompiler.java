package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.authoring.SchemePolicy;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.ViewValidation;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.FontRules;
import dev.nthings.tessera.internal.resource.OutputPaths;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.FontFace;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The page phases: [#prepare] lays out and validates, [HtmlWriter#emit] writes HTML. [#compile]
/// runs both for one page; `SiteCompiler` validates every page before emitting any.
public final class PageCompiler {
  private PageCompiler() {}

  /// Compiles one standalone page.
  public static CompiledPage compile(
      PageDocument document, CompilationSettings settings, List<FontFace> fonts) {
    var page = prepare(document, settings);
    var diagnostics = new ArrayList<>(page.warnings());
    settings.addDocumentStyles(page.styles(), diagnostics);
    var inline = settings.output() instanceof OutputMode.Inline;
    var css =
        FontRules.css(fonts, inline ? Asset::dataUrl : Asset::url)
            + page.styles().render(settings.theme());
    var assets = List.<Asset>of();
    DiagnosticSink report =
        (location, rule, message, fix) ->
            diagnostics.add(Diagnostic.error(rule, message, fix, page.locate(location), null));
    PageResources resources;
    switch (settings.output()) {
      case OutputMode.External external -> {
        resources =
            PageResources.external(
                css, external, BasePath.NONE, page.scripts(), page.workers(), report);
        var paths = new OutputPaths(diagnostics);
        for (var font : fonts) {
          font.files().forEach(file -> paths.file(file, "Font file"));
        }
        resources.assets().forEach(asset -> paths.file(asset, "Generated file"));
        page.mounts().generated().forEach(asset -> paths.file(asset, "Generated file"));
        page.mounts().dependencies().forEach(asset -> paths.file(asset, "Activation dependency"));
        assets = List.copyOf(paths.files().values());
      }
      case OutputMode.Inline() ->
          resources = PageResources.inline(css, page.scripts(), page.workers(), report);
    }
    WarningPolicy.requireNoErrors(diagnostics);
    var head =
        inline || fonts.isEmpty()
            ? SiteHead.NONE
            : new SiteHead(BasePath.NONE, null, FontRules.preloads(fonts), null);
    var written = HtmlWriter.emit(page, resources, head);
    return new CompiledPage(
        written.html(),
        css,
        assets,
        written.headers(),
        page.bundles(),
        resources.workers(page.file(), page.workers()),
        written.embedded(),
        diagnostics);
  }

  /// Lays out and validates a standalone page as the overload for a page with an address does.
  public static PreparedPage prepare(PageDocument document, CompilationSettings settings) {
    return prepare(
        document,
        null,
        document.seo().canonicalUrl(),
        settings,
        new BundlePublication(settings.output(), BasePath.NONE, settings.sources()));
  }

  /// Lays out and validates `document`, published at `address` (null for a standalone page) with
  /// `canonicalUrl` for its canonical link and `og:url`, without emitting HTML. `bundles` is shared
  /// by the pages of one compilation. Throws [CompilationException] if the document has authoring
  /// errors.
  public static PreparedPage prepare(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      CompilationSettings settings,
      BundlePublication bundles) {
    var pass = new DocumentPass(document, address, canonicalUrl, settings, bundles);
    var layout = pass.layout();
    var body = layout.bodyNodes();
    var head = layout.headNodes();
    var state = pass.state();
    var links =
        ViewValidation.checkDocument(body, head, settings.warnings().documentValidator(state));
    var targets = new LinkedHashSet<>(state.ids());
    targets.addAll(links.rawTargets());
    if (pass.mounts.script() != null) {
      MountRules.check(body, head, state);
    }
    var diagnostics =
        state.diagnostics().stream().map(issue -> locate(issue, document, address)).toList();
    WarningPolicy.requireNoErrors(diagnostics);
    return new PreparedPage(
        document,
        address,
        canonicalUrl,
        state.value(SchemePolicy.KEY).order(),
        pass.styles(),
        body,
        head,
        targets,
        links.outgoing(),
        state.transitions(),
        layout.headings(),
        pass.scripts(),
        pass.workers(),
        pass.mounts,
        diagnostics);
  }

  /// `location` within `document`, naming its route when it has an `address`, and its title.
  static Location locate(Location location, PageDocument document, @Nullable PageAddress address) {
    return new Location(
        address == null ? null : address.routePath(),
        document.title(),
        location.components(),
        location.tag(),
        location.domId(),
        location.source());
  }

  static Diagnostic locate(
      Diagnostic diagnostic, PageDocument document, @Nullable PageAddress address) {
    var first = diagnostic.firstOccurrence();
    return new Diagnostic(
        diagnostic.rule(),
        diagnostic.message(),
        diagnostic.fix(),
        locate(diagnostic.location(), document, address),
        first == null ? null : locate(first, document, address),
        diagnostic.severity());
  }
}
