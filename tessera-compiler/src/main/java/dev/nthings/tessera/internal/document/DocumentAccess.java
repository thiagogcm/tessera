package dev.nthings.tessera.internal.document;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.foundation.Registration;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Access to document builder data across packages in this module.
public final class DocumentAccess {
  private static final Registration<
          Function<DocumentElement, Placement.Host<DocumentContext, DocumentPayload>>>
      HOSTS = new Registration<>("Document host accessor");

  private static volatile Function<DocumentContent, @Nullable DocumentTree> builtins =
      content -> null;

  private DocumentAccess() {}

  /// Registers the lowering of built-in document components, which keep `expand` package-private.
  public static void registerBuiltin(Function<DocumentContent, @Nullable DocumentTree> lowering) {
    builtins = lowering;
  }

  /// Lowers a built-in document component, or returns null for any other content.
  public static @Nullable DocumentTree builtin(DocumentContent content) {
    return builtins.apply(content);
  }

  public static void registerHost(
      Function<DocumentElement, Placement.Host<DocumentContext, DocumentPayload>> accessor) {
    HOSTS.register(accessor);
  }

  public static Placement.Host<DocumentContext, DocumentPayload> host(DocumentElement element) {
    return HOSTS.get().apply(element);
  }
}
