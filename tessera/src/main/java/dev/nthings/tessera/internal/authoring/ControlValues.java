package dev.nthings.tessera.internal.authoring;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// Values for either the native defaults or the live bindings of a form control. Each absent
/// property is left to the browser.
public record ControlValues(
    @Nullable String value, @Nullable Boolean checked, @Nullable List<String> selectedValues) {

  public static final ControlValues NONE = new ControlValues(null, null, null);

  public ControlValues {
    selectedValues = selectedValues == null ? null : List.copyOf(selectedValues);
  }

  public boolean isEmpty() {
    return value == null && checked == null && selectedValues == null;
  }

  public ControlValues withValue(String value) {
    return new ControlValues(value, checked, selectedValues);
  }

  public ControlValues withChecked(boolean checked) {
    return new ControlValues(value, checked, selectedValues);
  }

  public ControlValues withSelectedValues(List<String> values) {
    return new ControlValues(value, checked, values);
  }
}
