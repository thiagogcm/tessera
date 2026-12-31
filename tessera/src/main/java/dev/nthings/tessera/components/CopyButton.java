package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Button that copies a fixed text string through the browser clipboard API (which requires a
/// secure context) and announces the result in an adjacent polite live region. In static output,
/// the page loads `tessera-copy.js` once regardless of how many copy buttons appear. A browser root
/// runs the buttons it renders itself.
public final class CopyButton extends BuiltinComponent
    implements Styled<CopyButton>, FluentBuilder<CopyButton> {

  private final String value;
  private String label = "Copy";
  private String copiedLabel = "Copied";
  private String failedLabel = "Copy failed";
  private List<IntoElement> content = List.of();
  private boolean showStatus = true;

  /// The control without its label and content, which can still change.
  private final Button button =
      Button.showing().tone(Tone.NEUTRAL).variant(Variant.OUTLINE).size(Size.SM);

  private @Nullable ElementRef controlsTarget;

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
    this.content = List.of(content);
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
    button.tone(tone);
    return this;
  }

  /// Sets the surface variant. Defaults to [Variant#OUTLINE].
  public CopyButton variant(Variant variant) {
    button.variant(variant);
    return this;
  }

  /// Sets the control size. Defaults to [Size#SM].
  public CopyButton size(Size size) {
    button.size(size);
    return this;
  }

  /// Drops default button visual styles while keeping clipboard behavior and status announcement.
  public CopyButton unstyled() {
    button.unstyled();
    return this;
  }

  @Override
  public CopyButton styles(StyleBlock block) {
    button.styles(block);
    return this;
  }

  @Override
  IntoElement expand(ViewContext context) {
    var control =
        button
            .toTagElement()
            .attr("data-tessera-copy", value)
            .attr("data-copied-label", copiedLabel)
            .attr("data-failed-label", failedLabel);
    if (content.isEmpty()) {
      control.text(label);
    } else {
      control.ariaLabel(label).children(content);
    }
    if (controlsTarget != null) {
      control.ariaControls(controlsTarget);
    }
    AuthoringAccess.get().tag(control).behavior = BundledBehavior.COPY;
    var status =
        span()
            .boolAttr("data-tessera-copy-status")
            .ariaLive(AriaLive.POLITE)
            .onlyIf(!showStatus, TagElement::visuallyHidden);
    return span().inlineFlex().itemsCenter().gap(Tokens.SPACE_2).children(control, status);
  }
}
