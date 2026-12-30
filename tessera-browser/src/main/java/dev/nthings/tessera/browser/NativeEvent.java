package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.TagName;
import org.graalvm.webimage.api.JSObject;

/// The JavaScript event behind every [BrowserEvent], dispatched to a handler bound on `target`, an
/// element with tag `tag`. The [EventType] of the handler selects the interface it receives.
/// Accessors read the native event when called, so a handler pays only for the properties it uses;
/// a property the event lacks, as when a script dispatches a plain `Event`, reads as its default.
record NativeEvent(JSObject event, JSObject target, TagName tag)
    implements BasicEvent,
        PointerEvent,
        WheelEvent,
        KeyboardEvent,
        ControlEvent,
        AnimationEvent,
        TransitionEvent {

  @Override
  public boolean directTarget() {
    return Dom.same(Dom.object(event, "target"), target);
  }

  @Override
  public String pseudoElement() {
    return Dom.string(event, "pseudoElement");
  }

  @Override
  public double elapsedSeconds() {
    return Dom.number(event, "elapsedTime");
  }

  @Override
  public String animationName() {
    return Dom.string(event, "animationName");
  }

  @Override
  public String propertyName() {
    return Dom.string(event, "propertyName");
  }

  @Override
  public String type() {
    return Dom.string(event, "type");
  }

  @Override
  public void preventDefault() {
    Dom.preventDefault(event);
  }

  @Override
  public boolean defaultPrevented() {
    return Dom.flag(event, "defaultPrevented");
  }

  @Override
  public void stopPropagation() {
    Dom.stopPropagation(event);
  }

  @Override
  public void stopImmediatePropagation() {
    Dom.stopImmediatePropagation(event);
  }

  @Override
  public boolean altKey() {
    return Dom.flag(event, "altKey");
  }

  @Override
  public boolean ctrlKey() {
    return Dom.flag(event, "ctrlKey");
  }

  @Override
  public boolean metaKey() {
    return Dom.flag(event, "metaKey");
  }

  @Override
  public boolean shiftKey() {
    return Dom.flag(event, "shiftKey");
  }

  @Override
  public int button() {
    return (int) Dom.number(event, "button");
  }

  @Override
  public int buttons() {
    return (int) Dom.number(event, "buttons");
  }

  @Override
  public int pointerId() {
    return (int) Dom.number(event, "pointerId");
  }

  @Override
  public String pointerType() {
    return Dom.string(event, "pointerType");
  }

  @Override
  public boolean isPrimary() {
    return Dom.flag(event, "isPrimary");
  }

  @Override
  public double pressure() {
    return Dom.number(event, "pressure");
  }

  @Override
  public double tiltX() {
    return Dom.number(event, "tiltX");
  }

  @Override
  public double tiltY() {
    return Dom.number(event, "tiltY");
  }

  @Override
  public double width() {
    return Dom.number(event, "width");
  }

  @Override
  public double height() {
    return Dom.number(event, "height");
  }

  @Override
  public boolean momentum() {
    return Dom.flag(event, "momentum");
  }

  @Override
  public Unit deltaMode() {
    return switch ((int) Dom.number(event, "deltaMode")) {
      case 1 -> Unit.LINE;
      case 2 -> Unit.PAGE;
      default -> Unit.PIXEL;
    };
  }

  @Override
  public double deltaX() {
    return Dom.wheelDelta(event, "deltaX");
  }

  @Override
  public double deltaY() {
    return Dom.wheelDelta(event, "deltaY");
  }

  @Override
  public double deltaZ() {
    return Dom.wheelDelta(event, "deltaZ");
  }

  @Override
  public double clientX() {
    return Dom.number(event, "clientX");
  }

  @Override
  public double clientY() {
    return Dom.number(event, "clientY");
  }

  @Override
  public int detail() {
    return (int) Dom.number(event, "detail");
  }

  @Override
  public String key() {
    return Dom.string(event, "key");
  }

  @Override
  public String code() {
    return Dom.string(event, "code");
  }

  @Override
  public boolean repeat() {
    return Dom.flag(event, "repeat");
  }

  @Override
  public boolean composing() {
    return Dom.flag(event, "isComposing");
  }

  @Override
  public ControlState control() {
    if (tag != HtmlTag.INPUT && tag != HtmlTag.TEXTAREA && tag != HtmlTag.SELECT) {
      throw new IllegalStateException(
          "Form state requires an input, textarea or select current target");
    }
    return ControlCodec.state(Dom.controlState(target, event));
  }
}
