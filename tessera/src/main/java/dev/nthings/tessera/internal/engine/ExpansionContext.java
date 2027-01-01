package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import java.util.ArrayList;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// The portable [ViewContext] of one expansion turn: its id scope, component path and call site
/// over the state shared by the whole expansion. `keyOwner` is the named ref that scopes keyed
/// content here. `frame` is the content frame whose direct children are expanded here, unless
/// scoped styles may place them, and `scopedColumns` whether the styles of the enclosing scope
/// place elements in grid columns. Document and live callbacks receive a context derived from it
/// with their family's operations. Derived contexts never change their parent.
public record ExpansionContext(
    ViewScope idScope,
    ViewState shared,
    Location location,
    @Nullable String keyOwner,
    TagName.Namespace namespace,
    @Nullable Location frame,
    boolean scopedColumns)
    implements ViewContext {

  @Override
  public <T> T state(StateKey<T> key) {
    return shared.value(key);
  }

  @Override
  public void report(String rule, String message, String fix) {
    shared.report(location, rule, message, fix);
  }

  /// The context of content that keeps this component path and id scope but leaves its parent for
  /// the end of the body, out of reach of what the elements around it imply.
  public ExpansionContext atDocumentEnd() {
    return withNamespace(TagName.Namespace.HTML).withFrame(null).withScopedColumns(false);
  }

  ExpansionContext withNamespace(TagName.Namespace namespace) {
    return namespace == this.namespace
        ? this
        : new ExpansionContext(
            idScope, shared, location, keyOwner, namespace, frame, scopedColumns);
  }

  /// This context among the direct children of `frame`, or outside any frame when it is null.
  ExpansionContext withFrame(@Nullable Location frame) {
    return Objects.equals(frame, this.frame)
        ? this
        : new ExpansionContext(
            idScope, shared, location, keyOwner, namespace, frame, scopedColumns);
  }

  ExpansionContext withScopedColumns(boolean scopedColumns) {
    return scopedColumns == this.scopedColumns
        ? this
        : new ExpansionContext(
            idScope, shared, location, keyOwner, namespace, frame, scopedColumns);
  }

  ExpansionContext withIdScope(String scopeId, boolean generated) {
    return withRootScope(idScope.extend(scopeId, generated));
  }

  /// This context moved into `scope`, replacing its id scope rather than nesting in it.
  public ExpansionContext withRootScope(ViewScope scope) {
    return new ExpansionContext(scope, shared, location, null, namespace, frame, scopedColumns);
  }

  ExpansionContext withKeyOwner(String owner) {
    return new ExpansionContext(idScope, shared, location, owner, namespace, frame, scopedColumns);
  }

  /// Java placement can help explain an untracked child. A source of imported content can only mark
  /// elements that were actually built by that importer.
  public @Nullable SourceLocation fallbackSource() {
    var source = location.source();
    return source != null && source.contentOrigin() == null ? source : null;
  }

  ExpansionContext withComponent(String component, @Nullable SourceLocation placedAt) {
    var enclosing = location.components();
    var path = new ArrayList<String>(enclosing.size() + 1);
    path.addAll(enclosing);
    path.add(component);
    return withPlacement(
        new Location(null, null, path, "", null, placedAt != null ? placedAt : fallbackSource()));
  }

  public ExpansionContext withPlacement(Location placedBy) {
    return new ExpansionContext(
        idScope, shared, placedBy, keyOwner, namespace, frame, scopedColumns);
  }
}
