package dev.nthings.tessera.support;

import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.ScopeStyle;

/// A scope around `host` with `styles`, for tests of the rules a scope writes.
public record Scoped(TagElement host, ScopeBlock styles) implements Scope {
  @Override
  public void configureScope(ScopeStyle scope) {
    styles.configure(scope);
  }

  @Override
  public TagElement expand(ViewContext context) {
    return host.copy();
  }
}
