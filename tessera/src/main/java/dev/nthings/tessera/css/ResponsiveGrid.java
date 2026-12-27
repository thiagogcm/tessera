package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/// Places a single set of children across multiple container sizes. Apply this block to the parent
/// and [#area] to each direct child. Both must query the same ancestor.
///
/// ```java
/// var layout = ResponsiveGrid.of(sizes, mode -> switch (mode) {
///   case SMALL -> GridTemplate.of("body").omit("rail");
///   case LARGE -> GridTemplate.of("rail body").columns(CssLength.rem(12), GridTrack.flexible());
/// });
/// div().container(sizes.container()).child(
///     div().styles(layout).children(
///         nav().styles(layout.area("rail")), article().styles(layout.area("body"))));
/// ```
///
/// Keep children in a meaningful reading order. CSS placement leaves DOM and tab order intact.
@CheckReturnValue
public final class ResponsiveGrid implements StyleBlock {
  private record Variant(Condition.Query query, GridTemplate template) {}

  private final List<Variant> variants;
  private final Map<String, StyleBlock> placements;

  private ResponsiveGrid(List<Variant> variants, Map<String, StyleBlock> placements) {
    this.variants = List.copyOf(variants);
    this.placements = Map.copyOf(placements);
  }

  /// Builds one template per registered mode, in order. Every area must appear at least once, and
  /// each mode must either place it or explicitly [GridTemplate#omit] it.
  public static <M extends Enum<M>> ResponsiveGrid of(
      Breakpoints<M> sizes, Function<M, GridTemplate> layout) {
    var variants = new ArrayList<Variant>();
    var placements = new LinkedHashMap<String, StyleBlock>();
    for (var mode : sizes.modes()) {
      var template = layout.apply(mode);
      variants.add(new Variant(sizes.only(mode), template));
      var map = template.areas();
      for (var name : map.names()) {
        placements.computeIfAbsent(name, map::area);
      }
    }
    for (int i = 0; i < variants.size(); i++) {
      var template = variants.get(i).template;
      var mode = sizes.modes().get(i);
      for (var name : template.omitted()) {
        if (!placements.containsKey(name)) {
          throw new IllegalArgumentException(
              "Mode " + mode + " omits an area never placed: " + name);
        }
      }
      for (var name : placements.keySet()) {
        if (!template.areas().names().contains(name) && !template.omitted().contains(name)) {
          throw new IllegalArgumentException("Mode " + mode + " must place or omit area: " + name);
        }
      }
    }
    return new ResponsiveGrid(variants, placements);
  }

  /// Places a child on the named lines and hides it only in modes that omit the area. Other modes
  /// retain the child's own display style. If the child also sets `display` in container queries,
  /// apply this block after them, because a later query can show an omitted child again. Place a
  /// built-in component through its root: `scopeStyles(s -> s.root(layout.area("rail")))`.
  public StyleBlock area(String name) {
    var placement = placements.get(name);
    if (placement == null) {
      throw new IllegalArgumentException("Unknown grid area: " + name);
    }
    return style -> {
      placement.configure(style);
      for (var variant : variants) {
        if (variant.template.omitted().contains(name)) {
          style.on(variant.query, s -> s.hidden());
        }
      }
    };
  }

  @Override
  public void configure(Declarations style) {
    for (var variant : variants) {
      style.on(variant.query, variant.template::apply);
    }
  }
}
