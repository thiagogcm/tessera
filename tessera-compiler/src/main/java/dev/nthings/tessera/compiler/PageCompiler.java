package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.view.LinkedNode;
import dev.nthings.tessera.internal.view.ViewValidation;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// The page phases: [#prepare] lays out and validates, [#emit] writes HTML. [Compiler] runs both
/// for one page; [SiteCompiler] validates every page before emitting any.
final class PageCompiler {
  // Children of these elements cannot be active div mounts in the parsed document.
  private static final Set<TagName> MOUNT_UNAVAILABLE =
      Set.of(
          HtmlTag.TEMPLATE,
          HtmlTag.TEXTAREA,
          HtmlTag.IFRAME,
          HtmlTag.STYLE,
          HtmlTag.SELECT,
          HtmlTag.OPTION,
          HtmlTag.OPTGROUP,
          HtmlTag.SELECTEDCONTENT);

  private PageCompiler() {}

  static CompiledPage compile(PageDocument document, Theme theme, OutputMode outputMode) {
    var prepared =
        prepare(document, null, document.seo().canonicalUrl(), new BundlePublication(outputMode));
    var moduleConflicts = ScriptModules.conflicts(prepared.scripts());
    if (!moduleConflicts.isEmpty()) {
      throw new CompilationException(moduleConflicts);
    }
    var css = prepared.stylesheet(theme);
    var diagnostics = new ArrayList<Diagnostic>();
    var resources =
        switch (outputMode) {
          case OutputMode.External external ->
              HtmlWriter.Resources.external(css, external, prepared.scripts());
          case OutputMode.Inline() ->
              HtmlWriter.Resources.inline(
                  css,
                  prepared.scripts(),
                  (location, rule, message, fix) ->
                      diagnostics.add(new Diagnostic(rule, message, fix, location)));
        };
    var paths = new OutputPaths(diagnostics);
    resources.assets().forEach(asset -> paths.generated(asset));
    if (outputMode instanceof OutputMode.External) {
      prepared.bundleAssets().forEach(asset -> paths.generated(asset));
    }
    if (!diagnostics.isEmpty()) {
      throw new CompilationException(diagnostics);
    }
    return new CompiledPage(
        emit(prepared, resources, List.of(), null),
        css,
        List.copyOf(paths.files().values()),
        prepared.responseHeaders(outputMode, resources));
  }

  /// Lays out and validates `document`, published at `address` (null for a standalone page) with
  /// `canonicalUrl` for its canonical link and `og:url`, without emitting HTML. Throws
  /// [CompilationException] if the document has authoring errors.
  static PreparedPage prepare(
      PageDocument document,
      @Nullable PageAddress address,
      @Nullable URI canonicalUrl,
      BundlePublication bundles) {
    var styles = new StyleSheet();
    var layout = DocumentPass.layout(document, address, canonicalUrl, styles, bundles);
    var state = layout.compilation();
    layout
        .contributions()
        .conflicts()
        .forEach(diagnostic ->
            state.diagnostics.add(CompilationState.atPage(diagnostic, document.title())));
    var bodyNodes = layout.bodyNodes();
    var headNodes = layout.headNodes();

    var links =
        ViewValidation.check(
                bodyNodes, headNodes, state.registeredDomIds, state.ambiguousDomIds, state::report)
            .checkDocument(bodyNodes, headNodes);
    links.forEach((url, location) -> state.outgoingLinks.put(url, state.location(location)));
    if (layout.contributions().bootstrap() != null) {
      validateMounts(bodyNodes, state, false);
      validateMounts(headNodes, state, true);
    }
    if (!state.diagnostics.isEmpty()) {
      throw new CompilationException(state.diagnostics);
    }

    return new PreparedPage(
        document,
        styles,
        bodyNodes,
        state.registeredDomIds,
        state.outgoingLinks,
        state.transitionLocations,
        headNodes,
        layout.headings(),
        layout.contributions().scripts(),
        layout.contributions().bundleAssets(),
        layout.contributions().bootstrap(),
        canonicalUrl);
  }

  private static void validateMounts(
      List<LinkedNode<String>> nodes, CompilationState state, boolean forbidden) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Tag<String> tag -> {
          var mount = tag.attributes().containsKey(BundlePublication.MOUNT_ATTRIBUTE);
          if (mount && forbidden) {
            state.report(
                tag.location(),
                "wasm-mount-placement",
                "Wasm mounts must be independent hosts in the body",
                "Place the mount outside the head, other mounts, and elements that cannot contain an active host.");
          }
          validateMounts(
              tag.children(), state, forbidden || mount || MOUNT_UNAVAILABLE.contains(tag.tag()));
        }
        case LinkedNode.Group<String> group -> validateMounts(group.children(), state, forbidden);
        default -> {}
      }
    }
  }

  /// Emits `prepared` with `resources`, the stylesheet and modules the page links or inlines: its
  /// own for a standalone page, or the shared ones of a site.
  static String emit(
      PreparedPage prepared,
      HtmlWriter.Resources resources,
      List<FontFace> preloads,
      @Nullable String speculationRules) {
    return HtmlWriter.emit(
        prepared.document(),
        prepared.bodyNodes(),
        prepared.headNodes(),
        resources,
        preloads,
        prepared.scripts(),
        prepared.bundleBootstrap(),
        prepared.bundleAssets(),
        speculationRules,
        prepared.canonicalUrl());
  }
}
