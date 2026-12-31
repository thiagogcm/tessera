package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Locator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// A private sample in one journey invocation. Only the source step and equality flags leave this
/// class. Re-read the target after an interaction, including after a reload or remount.
final class JourneyCheckpoint {
  record Comparison(int checkpointStep, Map<String, Boolean> equal) {
    String describeFailure() {
      var changed = equal.keySet().stream().filter(key -> !equal.get(key)).toList();
      return "Compared with checkpoint step "
          + checkpointStep
          + ", properties changed or became unavailable: "
          + String.join(", ", changed)
          + ".";
    }
  }

  private final int step;
  private final Map<?, ?> values;

  private JourneyCheckpoint(int step, Map<?, ?> values) {
    this.step = step;
    this.values = values;
  }

  static JourneyCheckpoint read(int step, Locator target, List<String> properties) {
    var values = sample(target, properties);
    if (!values.keySet().containsAll(properties)) {
      throw new IllegalStateException("Unsupported checkpoint property");
    }
    return new JourneyCheckpoint(step, values);
  }

  Comparison compare(Locator target, List<String> properties) {
    var current = sample(target, properties);
    var equal = new LinkedHashMap<String, Boolean>();
    for (var name : properties) {
      equal.put(name, values.get(name).equals(current.get(name)));
    }
    return new Comparison(step, equal);
  }

  private static Map<?, ?> sample(Locator target, List<String> properties) {
    // Read all requested properties in the same browser task. An unsupported property is absent,
    // so two missing values cannot give a false pass.
    return (Map<?, ?>)
        target.evaluate(
            """
            (e, keys) => {
              const state = (/* state */)(e);
              const result = {};
              for (const key of keys) {
                switch (key) {
                  case 'value':
                    if (e.matches('input:not([type=file]),textarea')) result.value = e.value;
                    if (e.matches('select')) result.value = Array.from(e.selectedOptions, o => o.value);
                    break;
                  case 'selection':
                    if (e.matches('input,textarea') && e.selectionStart !== null) {
                      result.selection = [e.selectionStart, e.selectionEnd, e.selectionDirection];
                    }
                    break;
                  case 'scroll':
                    result.scroll = [e.scrollLeft, e.scrollTop];
                    break;
                  case 'pageScroll':
                    result.pageScroll = [scrollX, scrollY];
                    break;
                  default:
                    if (Object.hasOwn(state, key)) result[key] = state[key];
                }
              }
              return result;
            }
            """
                .replace("/* state */", BrowserJourney.STATE),
            properties);
  }
}
