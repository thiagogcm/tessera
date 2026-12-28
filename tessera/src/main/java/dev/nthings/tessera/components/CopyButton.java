package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import org.jspecify.annotations.Nullable;

/// Button that copies a fixed text string through the browser clipboard API (which requires a
/// secure context) and announces the result in an adjacent polite live region. In static output,
/// the page loads `tessera-copy.js` once regardless of how many copy buttons appear.
public final class CopyButton extends BuiltinComponent
    implements Styled<CopyButton>, FluentBuilder<CopyButton> {

  private final String value;
  private String label = "Copy";
  private String copiedLabel = "Copied";
  private String failedLabel = "Copy failed";
  private IntoElement @Nullable [] content;
  private Tone tone = Tone.NEUTRAL;
  private Variant variant = Variant.OUTLINE;
  private Size size = Size.SM;
  private boolean styled = true;
  private boolean showStatus = true;
  private @Nullable ElementRef controlsTarget;
  private @Nullable Declarations refinements;

  private CopyButton(String value) {
    this.value = value;
  }

  /// Creates a copy button whose clipboard payload is `value`.
  public static CopyButton of(String value) {
    return new CopyButton(value);
  }

  @Override
  public CopyButton self() {
    return this;
  }

  /// Sets the button's label (or accessible name when custom content is supplied).
  public CopyButton label(String label) {
    this.label = label;
    return this;
  }

  /// Sets custom visible content inside the button while keeping [#label(String)] as `aria-label`.
  public CopyButton content(IntoElement... content) {
    this.content = content.clone();
    return this;
  }

  /// Sets the live-region status message announced after copying succeeds. Defaults to `"Copied"`.
  public CopyButton copiedLabel(String copiedLabel) {
    this.copiedLabel = copiedLabel;
    return this;
  }

  /// Sets the live-region status message announced after copying fails. Defaults to `"Copy
  /// failed"`.
  public CopyButton failedLabel(String failedLabel) {
    this.failedLabel = failedLabel;
    return this;
  }

  /// Visually hides the adjacent status message while keeping it announced to assistive technology.
  public CopyButton hiddenStatus() {
    this.showStatus = false;
    return this;
  }

  /// Associates this button with the element holding the copied text via `aria-controls`.
  public CopyButton ariaControls(ElementRef target) {
    this.controlsTarget = target;
    return this;
  }

  /// Sets the semantic color. Defaults to [Tone#NEUTRAL].
  public CopyButton tone(Tone tone) {
    this.tone = tone;
    return this;
  }

  /// Sets the surface variant. Defaults to [Variant#OUTLINE].
  public CopyButton variant(Variant variant) {
    this.variant = variant;
    return this;
  }

  /// Sets the control size. Defaults to [Size#SM].
  public CopyButton size(Size size) {
    this.size = size;
    return this;
  }

  /// Drops default button visual styles while keeping clipboard behavior and status announcement.
  public CopyButton unstyled() {
    this.styled = false;
    return this;
  }

  @Override
  public CopyButton styles(StyleBlock block) {
    if (refinements == null) {
      refinements = new Declarations();
    }
    refinements.styles(block);
    return this;
  }

  @Override
  IntoElement expand(ViewContext context) {
    var button =
        (content == null ? Button.of(label) : Button.of(label, content))
            .onlyIf(!styled, Button::unstyled)
            .tone(tone)
            .variant(variant)
            .size(size)
            .toTagElement()
            .attr("data-tessera-copy", value)
            .attr("data-copied-label", copiedLabel)
            .attr("data-failed-label", failedLabel);
    button.ifPresent(refinements, (target, rules) -> target.styles(s -> s.mergeFrom(rules)));
    if (controlsTarget != null) {
      button.ariaControls(controlsTarget);
    }
    AuthoringAccess.get().tag(button).behavior = BundledBehavior.COPY;
    var status =
        span()
            .boolAttr("data-tessera-copy-status")
            .ariaLive(AriaLive.POLITE)
            .onlyIf(!showStatus, TagElement::visuallyHidden);
    return span().inlineFlex().itemsCenter().gap(Tokens.SPACE_2).children(button, status);
  }
}
