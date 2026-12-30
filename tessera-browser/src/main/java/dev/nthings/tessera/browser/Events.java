package dev.nthings.tessera.browser;

/// Typed browser event keys for [LiveElement#on].
public final class Events {

  private Events() {}

  // --- Pointer and mouse events -------------------------------------------------------------

  public static final EventType<PointerEvent> CLICK = new EventType<>("click", PointerEvent.class);
  public static final EventType<MouseEvent> DBLCLICK =
      new EventType<>("dblclick", MouseEvent.class);
  public static final EventType<PointerEvent> CONTEXTMENU =
      new EventType<>("contextmenu", PointerEvent.class);
  public static final EventType<PointerEvent> POINTERDOWN =
      new EventType<>("pointerdown", PointerEvent.class);
  public static final EventType<PointerEvent> POINTERUP =
      new EventType<>("pointerup", PointerEvent.class);
  public static final EventType<PointerEvent> POINTERCANCEL =
      new EventType<>("pointercancel", PointerEvent.class);
  public static final EventType<PointerEvent> GOTPOINTERCAPTURE =
      new EventType<>("gotpointercapture", PointerEvent.class);
  public static final EventType<PointerEvent> LOSTPOINTERCAPTURE =
      new EventType<>("lostpointercapture", PointerEvent.class);
  public static final EventType<PointerEvent> POINTEROVER =
      new EventType<>("pointerover", PointerEvent.class);
  public static final EventType<PointerEvent> POINTEROUT =
      new EventType<>("pointerout", PointerEvent.class);

  public static final EventType<PointerEvent> POINTERMOVE =
      new EventType<>("pointermove", PointerEvent.class);
  public static final EventType<PointerEvent> POINTERENTER =
      new EventType<>("pointerenter", PointerEvent.class);
  public static final EventType<PointerEvent> POINTERLEAVE =
      new EventType<>("pointerleave", PointerEvent.class);
  public static final EventType<MouseEvent> MOUSEDOWN =
      new EventType<>("mousedown", MouseEvent.class);
  public static final EventType<MouseEvent> MOUSEUP = new EventType<>("mouseup", MouseEvent.class);
  public static final EventType<MouseEvent> MOUSEMOVE =
      new EventType<>("mousemove", MouseEvent.class);
  public static final EventType<WheelEvent> WHEEL = new EventType<>("wheel", WheelEvent.class);

  // --- Keyboard events ----------------------------------------------------------------------

  public static final EventType<KeyboardEvent> KEYDOWN =
      new EventType<>("keydown", KeyboardEvent.class);
  public static final EventType<KeyboardEvent> KEYUP =
      new EventType<>("keyup", KeyboardEvent.class);

  // --- Form control events ------------------------------------------------------------------

  public static final EventType<ControlEvent> INPUT = new EventType<>("input", ControlEvent.class);
  public static final EventType<ControlEvent> CHANGE =
      new EventType<>("change", ControlEvent.class);

  // --- CSS motion events --------------------------------------------------------------------

  public static final EventType<AnimationEvent> ANIMATIONEND =
      new EventType<>("animationend", AnimationEvent.class);
  public static final EventType<AnimationEvent> ANIMATIONCANCEL =
      new EventType<>("animationcancel", AnimationEvent.class);
  public static final EventType<TransitionEvent> TRANSITIONEND =
      new EventType<>("transitionend", TransitionEvent.class);
  public static final EventType<TransitionEvent> TRANSITIONCANCEL =
      new EventType<>("transitioncancel", TransitionEvent.class);

  // --- Form, focus, overlay, and media events -----------------------------------------------

  public static final EventType<BasicEvent> SUBMIT = new EventType<>("submit", BasicEvent.class);
  public static final EventType<BasicEvent> RESET = new EventType<>("reset", BasicEvent.class);
  public static final EventType<BasicEvent> FOCUS = new EventType<>("focus", BasicEvent.class);
  public static final EventType<BasicEvent> BLUR = new EventType<>("blur", BasicEvent.class);
  public static final EventType<BasicEvent> FOCUSIN = new EventType<>("focusin", BasicEvent.class);
  public static final EventType<BasicEvent> FOCUSOUT =
      new EventType<>("focusout", BasicEvent.class);
  public static final EventType<BasicEvent> CLOSE = new EventType<>("close", BasicEvent.class);
  public static final EventType<BasicEvent> CANCEL = new EventType<>("cancel", BasicEvent.class);
  public static final EventType<BasicEvent> TOGGLE = new EventType<>("toggle", BasicEvent.class);
  public static final EventType<BasicEvent> PLAY = new EventType<>("play", BasicEvent.class);
  public static final EventType<BasicEvent> PAUSE = new EventType<>("pause", BasicEvent.class);
  public static final EventType<BasicEvent> ENDED = new EventType<>("ended", BasicEvent.class);

  /// Creates an event key for a custom or unlisted native event `name`. Throws
  /// IllegalArgumentException if `name` is blank.
  public static EventType<BasicEvent> custom(String name) {
    return new EventType<>(name, BasicEvent.class);
  }
}
