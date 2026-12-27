package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/// A portable `layout` with the backend content placed in it, by the identity of each place. The
/// layout holds only [PortableNode.Place]s, so portable content never refers to a backend type.
public record Composition<N>(Element layout, Map<Object, N> placed) {

  public Composition {
    placed = Map.copyOf(placed);
  }

  /// Builds the layout, lowering each placed value with `capture` when it is placed.
  public static <C, N> Composition<N> of(
      Function<Placer<C>, ? extends IntoElement> layout, Function<C, N> capture) {
    var placed = new HashMap<Object, N>();
    var root =
        layout.apply(content -> {
          var identity = new Object();
          placed.put(identity, capture.apply(content));
          return AuthoringAccess.get().place(new PortableNode.Place(identity));
        });
    return new Composition<>(root.intoElement(), placed);
  }
}
