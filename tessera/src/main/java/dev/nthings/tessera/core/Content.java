package dev.nthings.tessera.core;

import dev.nthings.tessera.internal.authoring.PortableNode;

/// Anything that can be placed in a page or a browser root: an [Element], a [Component], a [Scope],
/// a built-in component, or content that only one of the two can lower. Every builder accepts it,
/// so a table of contents goes into a `Callout` and a button with a handler into a `Card` without
/// an adapter.
///
/// The compiler module adds content for documents, such as raw HTML, footnotes and document
/// components. The browser module adds content for browser roots, such as elements with handlers
/// and effects. Placing content where it cannot run is reported at its position: document content
/// in a browser root as `document-only-content`, and live content in a page as `live-outside-root`.
///
/// To write a builder of your own, implement [#intoElement()] by returning the content it builds.
public interface Content {

  /// Lowers this value to an [Element]. Builders call it when the value is added to a parent.
  Element intoElement();

  /// Gives this content a stable identity among its siblings, so a live backend keeps its DOM,
  /// focus and form state when siblings are inserted, removed or reordered, and replaces it when
  /// the key changes. Ids bound inside it, generated ones and [ElementRef#scoped(String)] alike,
  /// are scoped by `key` and the nearest enclosing element bound to a named ref, instead of by
  /// position, so an item's ids and the links to them stay the same wherever it moves. The content
  /// is emitted in place, without a wrapper element.
  ///
  /// Keys are compared exactly and only among the children of one parent: give each sibling a
  /// distinct key, or the page fails with `duplicate-key`. Calling `key` again replaces the key.
  /// Throws IllegalArgumentException if `key` is blank.
  default Element key(String key) {
    return new PortablePlacement(new PortableNode.Keyed(key, intoElement()));
  }
}
