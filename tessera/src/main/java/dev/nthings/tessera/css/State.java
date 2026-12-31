package dev.nthings.tessera.css;

/// An element state for [Styled#on(Condition, StyleBlock)], emitted as a nested selector rule.
/// [Group#state(State)] applies the same state to an ancestor group instead. Every state adds the
/// specificity of one pseudo-class: the not-disabled guard of `HOVER` and `ACTIVE` is wrapped in
/// `:where()`, which adds none. Rules are emitted in constant order, not call order, so when two
/// states match at once the later constant wins: `ACTIVE` overrides `HOVER`, and `DISABLED`
/// overrides every other state. A state rule nested in a [ScopeStyle] rule is as specific as the
/// raw selector with the pseudo-class appended, so `select(":scope a", s -> s.on(State.HOVER,
/// ...))` matches `:scope a:hover`.
public enum State implements Condition {
  /// `:hover`, while the element is not disabled.
  HOVER(enabled(":hover")),
  /// `:focus-within`: the element or a descendant has focus, however it got there.
  FOCUS_WITHIN(":focus-within"),
  /// `:focus-visible`: keyboard focus, or focus the browser decides to show.
  FOCUS_VISIBLE(":focus-visible"),
  /// `:active` (pressed), while the element is not disabled.
  ACTIVE(enabled(":active")),
  /// `:checked`, for checkboxes, radios and options.
  CHECKED(":checked"),
  /// `:open`, for an open `<details>`, `<dialog>` or `<select>` picker.
  OPEN(":open"),
  /// A visible popover, including an open dropdown.
  POPOVER_OPEN(":popover-open"),
  /// An ARIA tab or option selected by the user.
  SELECTED("[aria-selected=\"true\"]"),
  /// A current page, step, location or other non-false ARIA current item.
  CURRENT("[aria-current]:not(:where([aria-current=\"false\" i],[aria-current=\"\"]))"),
  /// The element addressed by the current URL fragment.
  TARGET(":target"),
  /// A toggle button with `aria-pressed="true"`.
  PRESSED("[aria-pressed=\"true\"]"),
  /// A control with `aria-expanded="true"`.
  EXPANDED("[aria-expanded=\"true\"]"),
  /// An element with `aria-busy="true"`, such as a busy button.
  BUSY("[aria-busy=\"true\"]"),
  /// An explicitly invalid control, or `:user-invalid` when the application leaves validity to the
  /// browser. Keep each branch at one unit of specificity.
  USER_INVALID(":is(:user-invalid:not(:where([aria-invalid])),[aria-invalid=\"true\" i])"),
  /// Native success feedback only when the application leaves validity to the browser.
  USER_VALID(":user-valid:not(:where([aria-invalid]))"),
  /// A disabled native control or an explicitly unavailable ARIA control. For the latter the
  /// application must also guard its event handlers.
  DISABLED(":is(" + disabledControls() + ")");

  private static String disabledControls() {
    return ":disabled,[aria-disabled=\"true\" i]";
  }

  private static String enabled(String pseudo) {
    return pseudo + ":not(:where(" + disabledControls() + "))";
  }

  /// Matches any of the supplied states. Equivalent sets share one rule. Its position in the
  /// cascade follows the last supplied constant in declaration order. Nest `on` calls to require
  /// several states at the same time.
  public static Condition anyOf(State first, State... others) {
    var states = StateMatch.ordered(first, others);
    return states.size() == 1 ? states.getFirst() : new StateMatch(null, states);
  }

  /// The CSS suffix for an element matching any supplied state, with one unit of specificity.
  public static String selector(State first, State... others) {
    return StateMatch.selector(StateMatch.ordered(first, others));
  }

  private final String pseudoClasses;
  private final String prelude;

  State(String pseudoClasses) {
    this.pseudoClasses = pseudoClasses;
    this.prelude = "&" + pseudoClasses;
  }

  /// The pseudo-classes that match the state, such as
  /// `:hover:not(:where(:disabled,[aria-disabled="true" i]))`.
  String pseudoClasses() {
    return pseudoClasses;
  }

  /// The prelude that opens the nested rule, such as
  /// `&:hover:not(:where(:disabled,[aria-disabled="true" i]))`.
  String prelude() {
    return prelude;
  }
}
