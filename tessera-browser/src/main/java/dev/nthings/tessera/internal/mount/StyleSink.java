package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.internal.css.CssUrls;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.foundation.BasePath;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// The constructed stylesheet of one root: its base rules and the rules its renders use.
///
/// A rule is inserted before the first tree that uses it is committed. Cascade layers order the
/// rules, so the order of insertion does not matter, nor does a copy in the sheet of another root.
/// Unused rules stay for later renders, until more than [#RETAINED_UNUSED] have collected: style
/// values that change on every render do not grow the sheet without bound.
final class StyleSink {
  private static final int RETAINED_UNUSED = 512;

  private final JSObject sheet = Dom.adoptStyleSheet();

  /// The inserted render rules by [StyleSheet.Rule#key()]; `null` for a rule the browser dropped.
  private final Map<String, @Nullable JSObject> inserted = new HashMap<>();

  private final BasePath basePath;

  StyleSink(Theme theme, BasePath basePath) {
    this.basePath = basePath;
    insert(StyleSheet.LAYER_ORDER);
    StyleSheet.embeddedBaseRules(theme).forEach(this::insert);
  }

  private @Nullable JSObject insert(String css) {
    return Dom.insertRule(sheet, CssUrls.publish(css, basePath));
  }

  /// Inserts the rules of a candidate that the sheet lacks.
  void add(List<StyleSheet.Rule> rules) {
    for (var rule : rules) {
      if (!inserted.containsKey(rule.key())) {
        inserted.put(rule.key(), insert(rule.css()));
      }
    }
  }

  /// Deletes the rules other than `used`, those of the committed tree, once too many collected.
  void trim(List<StyleSheet.Rule> used) {
    if (inserted.size() <= used.size() + RETAINED_UNUSED) {
      return;
    }
    var keys = new HashSet<String>();
    used.forEach(rule -> keys.add(rule.key()));
    var unused = Dom.ruleSet();
    inserted.forEach((key, rule) -> {
      if (rule != null && !keys.contains(key)) {
        Dom.addRule(unused, rule);
      }
    });
    inserted.keySet().retainAll(keys);
    Dom.deleteRules(sheet, unused);
  }

  void close() {
    Dom.dropStyleSheet(sheet);
  }
}
