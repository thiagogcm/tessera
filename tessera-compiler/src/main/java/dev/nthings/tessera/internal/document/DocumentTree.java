package dev.nthings.tessera.internal.document;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Content that only the static compiler lowers, as the shared tree carries it.
public record DocumentTree(Placement<DocumentContext, DocumentPayload> node)
    implements BackendContent {

  /// Places a component of class `type` whose body `expand` builds in the document context. Source
  /// tracking records the call that places it.
  public static DocumentTree component(
      Class<?> type, Function<DocumentContext, ? extends Content> expand) {
    return new DocumentTree(new Placement.OfComponent<>(type, SourceProvenance.capture(), expand));
  }

  public static DocumentTree scope(DocumentScope scope) {
    return new DocumentTree(
        new Placement.OfScope<>(
            scope,
            SourceProvenance.capture(),
            context -> new Placement.Host<>(scope.expand(context), null)));
  }

  @Override
  public String describe() {
    return node.describe();
  }

  /// The placements only the static compiler lowers.
  public sealed interface Special extends Placement.Extension<DocumentContext, DocumentPayload> {}

  /// Content with no element of its own. `readable` tells whether it supplies readable text, and
  /// `source` where it was created, if known.
  public record Leaf(DocumentPayload payload, boolean readable, @Nullable SourceLocation source)
      implements Special {
    @Override
    public String describe() {
      return payload instanceof DocumentPayload.Script ? "A script element" : "Raw HTML";
    }
  }

  public record Deferred(Element child, int priority) implements Special {
    @Override
    public String describe() {
      return "Deferred content";
    }
  }

  /// Live content that a page shows as it looks before its root starts.
  public record Still(Element child) implements Special {
    @Override
    public String describe() {
      return "Still content";
    }
  }

  public record Late(Function<DocumentContext, ? extends Content> content) implements Special {
    @Override
    public String describe() {
      return "Late content";
    }
  }

  /// A Wasm host with the page-wide DOM id `id`, whose fallback content shares the id scope the
  /// live root renders in.
  public record Mount(
      String id, String view, WasmBundle bundle, WasmActivation activation, Element fallback)
      implements Special {
    @Override
    public String describe() {
      return "A Wasm mount";
    }
  }
}
