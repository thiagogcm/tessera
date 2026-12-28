package dev.nthings.tessera.internal.document;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.owasp.encoder.Encode;

/// Document content lowered at the place that authored it, ready for a parent or the compiler.
public record DocumentTree(Placement<DocumentContext, String> node) implements DocumentContent {

  /// Lowers `content` at the moment it is placed, so source tracking records the placing call.
  public static DocumentTree of(DocumentContent content) {
    return switch (content) {
      case DocumentTree tree -> tree;
      case IntoElement portable ->
          new DocumentTree(new Placement.Portable<>(portable.intoElement()));
      case DocumentElement element -> new DocumentTree(DocumentAccess.host(element));
      case DocumentComponent component -> component(component.getClass(), component::expand);
      case DocumentScope scope ->
          new DocumentTree(
              new Placement.OfScope<>(
                  scope,
                  SourceProvenance.capture(),
                  context -> DocumentAccess.host(scope.expand(context))));
      default -> {
        var builtin = DocumentAccess.builtin(content);
        if (builtin == null) {
          throw new IllegalArgumentException(
              content.getClass().getName()
                  + " is not placeable: implement DocumentComponent or DocumentScope");
        }
        yield builtin;
      }
    };
  }

  /// The placement `content` lowers to.
  public static Placement<DocumentContext, String> capture(DocumentContent content) {
    return of(content).node;
  }

  /// Places a component of class `type` whose body `expand` builds in the document context.
  public static DocumentTree component(
      Class<?> type, Function<DocumentContext, ? extends DocumentContent> expand) {
    return new DocumentTree(
        new Placement.OfComponent<>(
            type, SourceProvenance.capture(), context -> capture(expand.apply(context))));
  }

  @Override
  public DocumentTree key(String key) {
    return new DocumentTree(node.key(key));
  }

  /// The placements only the static compiler lowers.
  public sealed interface Special extends Placement.Extension<DocumentContext, String> {}

  public record Raw(String html) implements Special {
    private static final Pattern SCRIPT_CLOSE =
        Pattern.compile("</script", Pattern.CASE_INSENSITIVE);

    /// A `<script>` element of `type` with the trusted `source`, escaped by
    /// [#escapeScript(String)].
    public static Raw script(String type, String source) {
      return new Raw(
          "<script type=\""
              + Encode.forHtmlAttribute(type)
              + "\">"
              + escapeScript(source)
              + "</script>");
    }

    /// `source` with its literal `</script` escaped, so it cannot close its element.
    public static String escapeScript(String source) {
      return SCRIPT_CLOSE.matcher(source).replaceAll("<\\\\/script");
    }
  }

  public record Deferred(Placement<DocumentContext, String> child, int priority)
      implements Special {}

  public record Late(Function<DocumentContext, ? extends DocumentContent> content)
      implements Special {}

  /// A Wasm host with the page-wide DOM id `id`, whose fallback content shares the id scope the
  /// live root renders in.
  public record Mount(
      String id,
      String view,
      WasmBundle bundle,
      WasmActivation activation,
      Placement<DocumentContext, String> fallback)
      implements Special {}
}
