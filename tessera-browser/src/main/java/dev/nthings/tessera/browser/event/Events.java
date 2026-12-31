package dev.nthings.tessera.browser.event;

/// Typed browser event keys for [LiveElement#on][dev.nthings.tessera.browser.LiveElement#on].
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

  public static final EventType<BrowserEvent> SUBMIT =
      new EventType<>("submit", BrowserEvent.class);
  public static final EventType<BrowserEvent> RESET = new EventType<>("reset", BrowserEvent.class);
  public static final EventType<BrowserEvent> FOCUS = new EventType<>("focus", BrowserEvent.class);
  public static final EventType<BrowserEvent> BLUR = new EventType<>("blur", BrowserEvent.class);
  public static final EventType<BrowserEvent> FOCUSIN =
      new EventType<>("focusin", BrowserEvent.class);
  public static final EventType<BrowserEvent> FOCUSOUT =
      new EventType<>("focusout", BrowserEvent.class);
  public static final EventType<BrowserEvent> CLOSE = new EventType<>("close", BrowserEvent.class);
  public static final EventType<BrowserEvent> CANCEL =
      new EventType<>("cancel", BrowserEvent.class);
  public static final EventType<BrowserEvent> TOGGLE =
      new EventType<>("toggle", BrowserEvent.class);
  public static final EventType<BrowserEvent> PLAY = new EventType<>("play", BrowserEvent.class);
  public static final EventType<BrowserEvent> PAUSE = new EventType<>("pause", BrowserEvent.class);
  public static final EventType<BrowserEvent> ENDED = new EventType<>("ended", BrowserEvent.class);

  /// Creates an event key for a custom or unlisted native event `name`. Throws
  /// IllegalArgumentException if `name` is blank.
  public static EventType<BrowserEvent> custom(String name) {
    return new EventType<>(name, BrowserEvent.class);
  }
}
