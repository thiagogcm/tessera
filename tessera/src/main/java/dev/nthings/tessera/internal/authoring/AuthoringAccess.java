package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.FragmentElement;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.foundation.Registration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Access to the data that the builders of the `core` package keep private.
public abstract class AuthoringAccess {
  // The empty element is a portable placement, whose initialization installs the core accessor.
  private static final Registration<AuthoringAccess> REGISTERED =
      new Registration<>("Core accessor", Elements::empty);

  protected AuthoringAccess() {}

  public record Ref(@Nullable String name, boolean pageLevel) {}

  public abstract TagData tag(TagElement element);

  public abstract List<Element> fragment(FragmentElement element);

  /// The node of an element that is neither a tag nor a fragment.
  public abstract PortableNode portable(Element placement);

  /// The element that places `node`.
  protected abstract Element place(PortableNode node);

  public abstract Ref reference(ElementRef ref);

  /// The value of `key` in `values`, created on first use.
  public abstract <T> T state(StateKey<T> key, Map<StateKey<?>, Object> values);

  /// Places `component`, which diagnostics name `type`.
  public final Element component(Class<?> type, Component component) {
    return place(new PortableNode.ComponentPlacement(component, type, SourceProvenance.capture()));
  }

  public static void register(AuthoringAccess access) {
    REGISTERED.register(access);
  }

  public static AuthoringAccess get() {
    return REGISTERED.get();
  }
}
