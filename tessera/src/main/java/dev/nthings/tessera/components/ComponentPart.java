package dev.nthings.tessera.components;

/// A styling target published by component `C`. Use its constants, such as [CodeBlock#LINE], with
/// [ComponentStyle#part]. The component owns the selector and may change its markup.
public final class ComponentPart<C> {
  private final String selector;

  ComponentPart(String selector) {
    this.selector = selector;
  }

  String selector() {
    return selector;
  }
}
