package dev.nthings.tessera.browser;

/// Package-private base for built-in adaptive widgets so `expand` stays off their public API.
abstract class BuiltinLiveComponent implements LiveContent {

  abstract LiveContent expand(LiveContext context);

  @Override
  public final LiveTree intoLiveTree() {
    return LiveTree.component(getClass(), this::expand);
  }
}
