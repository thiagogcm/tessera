package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;

/// The pager moves between visible routes in the same group, in declaration order.
@CheckReturnValue
public final class NavigationMetadata {
  private final String title;
  private final @Nullable String group;
  private final boolean visible;

  private NavigationMetadata(String title, @Nullable String group, boolean visible) {
    this.title = title;
    this.group = group;
    this.visible = visible;
  }

  public static NavigationMetadata of(String title) {
    return new NavigationMetadata(title, null, true);
  }

  public NavigationMetadata withGroup(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Navigation group cannot be blank");
    }
    return new NavigationMetadata(title, name, visible);
  }

  public NavigationMetadata withHidden() {
    return new NavigationMetadata(title, group, false);
  }

  public String title() {
    return title;
  }

  public @Nullable String group() {
    return group;
  }

  public boolean visible() {
    return visible;
  }
}
