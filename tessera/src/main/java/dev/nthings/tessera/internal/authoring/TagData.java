package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Group;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.SourceLocation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Mutable data owned by one portable tag builder. Expansion copies the collections it needs.
public final class TagData {
  /// Attributes whose URL a browser navigates to or loads: a script URL there runs, and an id
  /// written there would become a URL that skips the URL checks.
  public static final Set<String> URL_ATTRIBUTES =
      Set.of(
          "href",
          "xlink:href",
          "src",
          "srcset",
          "imagesrcset",
          "action",
          "formaction",
          "poster",
          "data",
          "data-search-index");

  public final TagName tag;
  public @Nullable SourceLocation source;
  public final Declarations style = new Declarations();
  public final Map<String, String> attributes = new LinkedHashMap<>();

  /// The targets of each attribute that names other elements. Linking writes their DOM ids, joined
  /// with spaces, and for `href` as a `#` fragment. An unbound target is reported as
  /// `unbound-reference`, and the attribute is omitted.
  public final Map<String, List<ElementRef>> idReferences = new LinkedHashMap<>();

  public final List<Element> children = new ArrayList<>();

  /// Pages that share the tag may bind and read its refs at the same time.
  private final List<ElementRef> refs = new ArrayList<>(0);

  public final List<Group> groups = new ArrayList<>(0);

  public InitialControl initial = InitialControl.NONE;
  public Interaction interaction = Interaction.NONE;
  public @Nullable Declarations live;
  public @Nullable BundledBehavior behavior;
  public @Nullable TagElement tooltip;
  public boolean anchorSelf;
  public @Nullable ElementRef anchorTarget;
  public @Nullable TransitionKey transitionKey;
  public @Nullable OutlineHeading navigationHeading;
  public boolean unknownDimensions;

  public TagData(TagName tag, @Nullable SourceLocation source) {
    this.tag = tag;
    this.source = source;
  }

  public synchronized List<ElementRef> refs() {
    return List.copyOf(refs);
  }

  /// Binds `ref` unless it is bound already.
  public synchronized void bind(ElementRef ref) {
    // ElementRef keeps identity equality, so contains matches the same handle only.
    if (!refs.contains(ref)) {
      refs.add(ref);
    }
  }

  /// The first ref, or a new anonymous one bound now.
  public synchronized ElementRef ref() {
    if (refs.isEmpty()) {
      refs.add(ElementRef.anonymous());
    }
    return refs.getFirst();
  }

  public void requireChildren() {
    if (tag.isVoid()) {
      throw new IllegalStateException(
          "HTML5 void element <" + tag.tagName() + "> cannot have children");
    }
  }
}
