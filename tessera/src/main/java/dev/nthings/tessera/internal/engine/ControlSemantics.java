package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagName;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/// Control-element classification shared by validation, initial-state lowering and live control
/// bindings.
public final class ControlSemantics {
  private static final Map<String, InputType> TYPES_BY_WIRE =
      Stream.of(InputType.values())
          .collect(Collectors.toUnmodifiableMap(InputType::wireValue, Function.identity()));

  // The value property reflects the attribute in these modes, or cannot be set for file inputs.
  private static final Set<InputType> NON_EDITABLE_VALUE_TYPES =
      EnumSet.of(
          InputType.HIDDEN,
          InputType.BUTTON,
          InputType.SUBMIT,
          InputType.RESET,
          InputType.IMAGE,
          InputType.CHECKBOX,
          InputType.RADIO,
          InputType.FILE);

  private ControlSemantics() {}

  /// The type of an input. As in HTML, an absent or unknown keyword means text.
  static InputType inputType(Map<String, String> attributes) {
    var type = attributes.get("type");
    return type == null
        ? InputType.TEXT
        : TYPES_BY_WIRE.getOrDefault(type.toLowerCase(Locale.ROOT), InputType.TEXT);
  }

  /// Whether this element's value is user-edited state rather than a reflection of its `value`
  /// attribute: a textarea, a single select, or an input in value mode other than file. Live value
  /// bindings require it; an initial value only needs a settable `value` attribute.
  public static boolean hasEditableValue(TagName tag, Map<String, String> attributes) {
    return tag == HtmlTag.TEXTAREA
        || (tag == HtmlTag.SELECT && !attributes.containsKey("multiple"))
        || (tag == HtmlTag.INPUT && !NON_EDITABLE_VALUE_TYPES.contains(inputType(attributes)));
  }

  /// Whether this element has a native checked property.
  public static boolean isCheckable(TagName tag, Map<String, String> attributes) {
    if (tag != HtmlTag.INPUT) {
      return false;
    }
    var type = inputType(attributes);
    return type == InputType.CHECKBOX || type == InputType.RADIO;
  }
}
