/// Live rendering exported only to the browser backend (`dev.nthings.tessera.browser`).
/// [ViewRenderer] expands live placements into a [ViewSnapshot]: the linked
/// `internal.engine.LinkedNode` tree and its embedded `internal.css.StyleSheet.Rule`s. The backend
/// reads widget structure, control semantics and embedded-style constants from the internal
/// packages exported to it.
@NullMarked
package dev.nthings.tessera.internal.live;

import org.jspecify.annotations.NullMarked;
