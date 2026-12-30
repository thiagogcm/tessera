package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.ViewContext;

/// A page has one root color scheme. All of its pickers must agree before the first paint.
public final class SchemePolicy {
  public static final StateKey<SchemePolicy> KEY =
      StateKey.of("color schemes", SchemePolicy.class, SchemePolicy::new);
  private String order = "";

  private SchemePolicy() {}

  public void register(ViewContext context, String choices) {
    if (order.isEmpty()) {
      order = choices;
    } else if (!order.equals(choices)) {
      context.report(
          "color-scheme-choices",
          "Color scheme controls disagree on the page default or available choices",
          "Use the same choices in the same order on every picker on the page.");
    }
  }

  public String order() {
    return order;
  }
}
