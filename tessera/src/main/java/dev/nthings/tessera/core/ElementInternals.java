package dev.nthings.tessera.core;

import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.PortableNode;
import dev.nthings.tessera.internal.authoring.TagData;
import java.util.List;
import java.util.Map;

/// Opens the private data of this package's builders to the library.
final class ElementInternals extends AuthoringAccess {

  @Override
  public TagData tag(TagElement element) {
    return element.data;
  }

  @Override
  public List<Element> fragment(FragmentElement element) {
    return element.children;
  }

  @Override
  public PortableNode portable(Element placement) {
    return switch (placement) {
      case PortablePlacement(var node) -> node;
      case TagElement _, FragmentElement _ ->
          throw new IllegalArgumentException("Tags and fragments hold their own data");
    };
  }

  @Override
  protected Element place(PortableNode node) {
    return new PortablePlacement(node);
  }

  @Override
  public Ref reference(ElementRef ref) {
    return ref.data;
  }

  @Override
  public <T> T state(StateKey<T> key, Map<StateKey<?>, Object> values) {
    return key.type.cast(values.computeIfAbsent(key, _ -> key.initial.get()));
  }
}
