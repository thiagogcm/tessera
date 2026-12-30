package dev.nthings.tessera.document;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.ViewContext;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/// The [ViewContext] of document callbacks: [DocumentComponent] and [DocumentScope] expansion,
/// [Documents#late(Function)] content and document-end sections. Only static compilation supplies
/// it, so the operations below are available only to content placed in a document. Expansion state
/// lasts one page compilation. Outline headings are collected from elements that carry them; this
/// context does not register headings.
public interface DocumentContext extends ViewContext {

  /// Adds `content` to the page's `<head>`, after `<title>`, in contribution order. Nothing is
  /// deduplicated: N placements add N elements, so guard shared head content with
  /// [#state(StateKey)].
  void contributeHead(DocumentContent content);

  /// Adds `section` to the end of `<body>`, after the page's late elements. Only the first
  /// registration per `owner` counts; later ones are ignored.
  void atDocumentEnd(
      StateKey<?> owner, Function<DocumentContext, ? extends DocumentContent> section);

  /// Adds `script` once per page. Reusing its ID with different source or imports is an error.
  void contributeScript(PageScript script);

  /// Declares a dedicated module worker by its [ScriptModule#name()]. Only the entry's reachable
  /// files are published. Worker modules use relative static imports, re-exports and literal asset
  /// URLs. They run in their own global scope without the page's import map.
  void contributeWorker(ScriptModule worker);

  /// Where the page is published. Every route of a compiled site has an address, absolute when the
  /// site has a base URL; a page compiled on its own with [dev.nthings.tessera.compiler.Compiler]
  /// has none. Use it to build absolute links, or call [PageAddress#isCurrent(String)] to mark the
  /// current entry of a navigation with `aria-current`.
  Optional<PageAddress> address();

  /// The explicit canonical URL, otherwise the absolute publication URL when available.
  Optional<java.net.URI> canonicalUrl();

  /// Headings collected so far on this page, in collection order. A late callback sees every
  /// heading collected from the body. The first heading for a target is kept. An unbound target
  /// reports `unbound-reference` when the document is linked.
  List<OutlineHeading> headings();
}
