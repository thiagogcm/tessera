package dev.nthings.tessera.components;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.internal.components.WidgetBridge;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Opens the parts of this package's widgets to the library.
final class WidgetInternals extends WidgetBridge {

  @Override
  public Scope codeBlock(CodeBlock block, TagElement toolbar, boolean separate, ElementRef target) {
    return block.scoped(_ -> block.listing(toolbar, separate, target));
  }

  @Override
  public TabsParts tabs(
      ContentTabs tabs, ViewContext context, boolean controlled, @Nullable String selection) {
    return tabs.parts(context, controlled, selection);
  }

  @Override
  public FieldParts field(Field field) {
    return field.parts();
  }

  @Override
  public TagElement searchTrigger(SearchPalette palette) {
    return palette.triggerButton(List.of());
  }

  @Override
  public SearchParts search(SearchPalette palette) {
    return palette.parts();
  }

  @Override
  public String fallbackMedia(Picture picture) {
    return picture.fallbackMedia();
  }
}
