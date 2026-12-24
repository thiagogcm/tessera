package dev.nthings.tessera.compiler;

import dev.nthings.tessera.compiler.BundlePublication.File;
import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.ViewKey;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.document.DocumentNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// The document side of one page compilation: outline headings, head contributions, client
/// behaviors and end-of-body sections, as the [DocumentPass] backend receives them.
final class DocumentState {

  // ElementRef keeps identity equality, so targets are told apart by handle.
  private final Map<ElementRef, Contribution<OutlineHeading>> headings = new LinkedHashMap<>();
  private final List<Contribution<DocumentNode>> headElements = new ArrayList<>();
  private final Map<String, Contribution<PageScript>> behaviors = new LinkedHashMap<>();
  private final List<Diagnostic> conflicts = new ArrayList<>();
  private final OutputPaths bundleAssets = new OutputPaths(conflicts);
  private @Nullable File bootstrap;
  private final Set<ViewKey<?>> documentEndOwners = new HashSet<>();
  private final List<Contribution<Function<DocumentContext, ? extends DocumentContent>>>
      documentEndSections = new ArrayList<>();

  /// Content placed at a page-level position, with the component context that placed it.
  record Contribution<T>(T content, Location placedBy) {}

  void registerHeading(OutlineHeading heading, Location placedBy) {
    headings.putIfAbsent(heading.target(), new Contribution<>(heading, placedBy));
  }

  Collection<Contribution<OutlineHeading>> headings() {
    return Collections.unmodifiableCollection(headings.values());
  }

  void contributeHead(DocumentNode content, Location placedBy) {
    headElements.add(new Contribution<>(content, placedBy));
  }

  void atDocumentEnd(
      ViewKey<?> owner,
      Function<DocumentContext, ? extends DocumentContent> section,
      Location placedBy) {
    if (documentEndOwners.add(owner)) {
      documentEndSections.add(new Contribution<>(section, placedBy));
    }
  }

  void contributeScript(PageScript behavior, Location placedBy) {
    var first = behaviors.putIfAbsent(behavior.id(), new Contribution<>(behavior, placedBy));
    if (first != null && !first.content().equals(behavior)) {
      var origin = first.placedBy().describe();
      conflicts.add(
          new Diagnostic(
              "page-script-conflict",
              "Page script \""
                  + behavior.id()
                  + "\" differs from its first registration at "
                  + (origin.isBlank() ? "the document root" : origin),
              "Use identical source and imports for this ID, or choose a different ID.",
              placedBy));
    }
  }

  List<Diagnostic> conflicts() {
    return List.copyOf(conflicts);
  }

  void contributeBundle(BundlePublication.File script, BundlePublication.Entry entry) {
    bootstrap = script;
    bundleAssets.generated(script.asset());
    entry.assets().forEach(asset -> bundleAssets.generated(asset));
  }

  List<Asset> bundleAssets() {
    return List.copyOf(bundleAssets.files().values());
  }

  @Nullable File bootstrap() {
    return bootstrap;
  }

  List<PageScript> scripts() {
    return behaviors.values().stream().map(Contribution::content).toList();
  }

  /// Head contributions, in registration order; live, since laying one out may add more.
  List<Contribution<DocumentNode>> headElements() {
    return Collections.unmodifiableList(headElements);
  }

  /// End-of-page sections, in registration order; live, since laying one out may add more. Only the
  /// first section per owner key is kept.
  List<Contribution<Function<DocumentContext, ? extends DocumentContent>>> documentEndSections() {
    return Collections.unmodifiableList(documentEndSections);
  }
}
