package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/// The [DocumentContext] of a document callback: the portable operations of its expansion context
/// plus the document operations of its [DocumentPass]. Portable callbacks nested in the result
/// receive the portable context, not this one.
final class PageContext implements DocumentContext {

  private final ExpansionContext context;
  private final DocumentPass backend;

  PageContext(ExpansionContext context, DocumentPass backend) {
    this.context = context;
    this.backend = backend;
  }

  @Override
  public <T> T state(StateKey<T> key) {
    return context.state(key);
  }

  @Override
  public void report(String rule, String message, String fix) {
    context.report(rule, message, fix);
  }

  @Override
  public void contributeHead(DocumentContent content) {
    backend.contributeHead(DocumentTree.capture(content), context.location());
  }

  @Override
  public void atDocumentEnd(
      StateKey<?> owner, Function<DocumentContext, ? extends DocumentContent> section) {
    backend.atDocumentEnd(owner, section, context.location());
  }

  @Override
  public void contributeScript(PageScript script) {
    backend.contributeScript(script, context.location());
  }

  @Override
  public void contributeWorker(ScriptModule worker) {
    backend.contributeWorker(worker, context.location());
  }

  @Override
  public Optional<java.net.URI> canonicalUrl() {
    return Optional.ofNullable(backend.canonicalUrl);
  }

  @Override
  public Optional<PageAddress> address() {
    return Optional.ofNullable(backend.address);
  }

  @Override
  public List<OutlineHeading> headings() {
    return backend.headings();
  }
}
