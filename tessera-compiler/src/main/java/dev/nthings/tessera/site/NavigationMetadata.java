package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;

/// How navigation shows a page: its label, its group and whether it is visible. The pager moves
/// between visible routes in the same group, in declaration order.
@CheckReturnValue
public final class NavigationMetadata {
  private final String label;
  private final @Nullable String group;
  private final boolean visible;

  private NavigationMetadata(String label, @Nullable String group, boolean visible) {
    this.label = label;
    this.group = group;
    this.visible = visible;
  }

  public static NavigationMetadata of(String label) {
    return new NavigationMetadata(label, null, true);
  }

  /// Replaces the text of links to the page.
  public NavigationMetadata withLabel(String label) {
    return new NavigationMetadata(label, group, visible);
  }

  public NavigationMetadata withGroup(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Navigation group cannot be blank");
    }
    return new NavigationMetadata(label, name, visible);
  }

  public NavigationMetadata withHidden() {
    return new NavigationMetadata(label, group, false);
  }

  public String label() {
    return label;
  }

  public @Nullable String group() {
    return group;
  }

  public boolean visible() {
    return visible;
  }
}
