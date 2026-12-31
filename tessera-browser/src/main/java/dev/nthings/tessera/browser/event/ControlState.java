package dev.nthings.tessera.browser.event;

import java.util.List;

/// The state of a form control copied during an event, from [ControlEvent#control()]: its `value`,
/// whether a checkbox or radio is `checked`, the values of a multiple select's selected options in
/// document order, and whether an input method (IME) composition is in progress. While `composing`
/// is true the text is provisional; wait for the composition to end before validating or
/// reformatting it. One more `input` event follows the end of the composition, with the committed
/// text and `composing` false.
public record ControlState(
    String value, boolean checked, List<String> selectedValues, boolean composing) {

  public ControlState {
    selectedValues = List.copyOf(selectedValues);
  }
}
