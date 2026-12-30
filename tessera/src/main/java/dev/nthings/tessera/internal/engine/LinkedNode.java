package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.diagnostic.Location;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Linked view nodes shared by static compilation and live rendering. Linking has resolved element
/// references, late slots, control defaults and tooltip companions, so every node is ready for
/// validation, HTML emission or DOM reconciliation.
public sealed interface LinkedNode<M>
    permits LinkedNode.Tag, LinkedNode.Text, LinkedNode.Group, LinkedNode.Special {

  /// The content of a component, scope, fragment or keyed child, with no element wrapper. A live
  /// backend keeps its complete DOM range together and matches it by `key`, or by `definition`
  /// among unkeyed siblings; document output flattens it.
  record Group<M>(@Nullable String key, Object definition, List<LinkedNode<M>> children)
      implements LinkedNode<M> {
    public Group {
      children = Collections.unmodifiableList(children);
    }
  }

  /// The parts of a native control's markup supplied by typed initial declarations. `selection`
  /// marks both the select and each option its declaration selects.
  record Defaults(boolean value, boolean checked, boolean text, boolean selection) {
    public static final Defaults NONE = new Defaults(false, false, false, false);
  }

  /// A linked element, its reference attributes resolved. `payload` is metadata attached by the
  /// backend, such as a browser host's bindings. `unresolvedAttributes` names reference attributes
  /// left out because a target was reported missing or ambiguous, so validators skip secondary
  /// errors for them. `liveProperties` are the custom properties a live backend sets on the element
  /// for its live styles, and `defaults` the control markup it applies only on insertion.
  record Tag<M>(
      TagName tag,
      Location location,
      @Nullable M payload,
      Map<String, String> attributes,
      Set<String> unresolvedAttributes,
      List<LinkedNode<M>> children,
      Map<String, String> liveProperties,
      Defaults defaults)
      implements LinkedNode<M> {
    public Tag {
      attributes = attributes.isEmpty() ? Map.of() : Collections.unmodifiableMap(attributes);
      unresolvedAttributes =
          unresolvedAttributes.isEmpty()
              ? Set.of()
              : Collections.unmodifiableSet(unresolvedAttributes);
      children = Collections.unmodifiableList(children);
      liveProperties =
          liveProperties.isEmpty() ? Map.of() : Collections.unmodifiableMap(liveProperties);
    }

    /// Copies this tag with lowered control markup.
    Tag<M> withControlMarkup(
        Map<String, String> attributes, List<LinkedNode<M>> children, Defaults defaults) {
      return new Tag<>(
          tag,
          location,
          payload,
          attributes,
          unresolvedAttributes,
          children,
          liveProperties,
          defaults);
    }
  }

  /// Text content, HTML-escaped when emitted. Expansion produces it already linked.
  record Text<M>(String content) implements LinkedNode<M>, ViewNode<M> {}

  /// A backend-owned leaf. The structural passes only need to know if it supplies readable text.
  /// Expansion produces it already linked.
  record Special<M>(M payload, boolean readable) implements LinkedNode<M>, ViewNode<M> {}
}
