package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.FragmentElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.InitialControl;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Expanded content before linking. Late slots, unresolved references and tooltip companions exist
/// only here; [ViewExpansion] links them into [LinkedNode]s.
public sealed interface ViewNode<M>
    permits ViewNode.Tag,
        LinkedNode.Text,
        ViewNode.Group,
        ViewNode.Slot,
        LinkedNode.Special,
        ViewNode.Empty {

  /// The content of a component, scope, fragment or keyed child, emitted without a wrapper; `key`
  /// is the sibling key, if any.
  record Group<M>(
      @Nullable String key, Object definition, Location location, List<ViewNode<M>> children)
      implements ViewNode<M> {
    public Group {
      children = Collections.unmodifiableList(children);
    }

    Group<M> withKey(String key) {
      return new Group<>(key, definition, location, children);
    }
  }

  /// The transparent group of a fragment placed at `location`.
  static <M> Group<M> fragment(Location location, List<ViewNode<M>> children) {
    return new Group<>(null, FragmentElement.class, location, children);
  }

  /// An expanded element. Only expansion builds one, handing over collections it no longer touches,
  /// so linking reuses them without copying. `references` are the attributes that name other
  /// elements, `initial` the authored defaults of a control, and `companion` its tooltip, if any.
  record Tag<M>(
      TagName tag,
      Location location,
      @Nullable M payload,
      Map<String, String> attributes,
      Map<String, List<ElementRef>> references,
      List<ViewNode<M>> children,
      Map<String, String> liveProperties,
      InitialControl initial,
      @Nullable Tag<M> companion)
      implements ViewNode<M> {
    public Tag {
      attributes = attributes.isEmpty() ? Map.of() : Collections.unmodifiableMap(attributes);
      references = references.isEmpty() ? Map.of() : Collections.unmodifiableMap(references);
      children = Collections.unmodifiableList(children);
      liveProperties =
          liveProperties.isEmpty() ? Map.of() : Collections.unmodifiableMap(liveProperties);
    }

    Tag<M> withAttributes(Map<String, String> attributes) {
      return new Tag<>(
          tag,
          location,
          payload,
          attributes,
          references,
          children,
          liveProperties,
          initial,
          companion);
    }
  }

  /// Placeholder for a late element, filled by the backend that placed it.
  final class Slot<M> implements ViewNode<M> {
    private @Nullable ViewNode<M> content;

    public void fill(ViewNode<M> content) {
      this.content = content;
    }

    ViewNode<M> content() {
      var filled = content;
      if (filled == null) {
        throw new IllegalStateException("Late element was linked before it was laid out");
      }
      return filled;
    }
  }

  /// Content that emits nothing.
  record Empty<M>() implements ViewNode<M> {}
}
