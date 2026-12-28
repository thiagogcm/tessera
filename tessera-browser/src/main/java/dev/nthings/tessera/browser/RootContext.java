package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.ViewContext;

/// The [LiveContext] of one render callback: the portable operations of its expansion context and
/// the owning root.
record RootContext(ViewContext base, BrowserRoot root) implements LiveContext {

  @Override
  public <T> T state(StateKey<T> key) {
    return base.state(key);
  }

  @Override
  public void report(String rule, String message, String fix) {
    base.report(rule, message, fix);
  }
}
