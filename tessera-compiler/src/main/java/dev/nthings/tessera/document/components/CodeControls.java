package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.WidgetBridge;

/// Adds optional document controls to a portable [CodeBlock]. Each placement has independent
/// controls. The original listing can still be placed by itself without a script.
public final class CodeControls extends BuiltinDocumentComponent
    implements FluentBuilder<CodeControls> {
  private static final PageScript SCRIPT =
      PageScript.fromResource("tessera-code-controls", CodeControls.class, "code-controls.js");

  private final CodeBlock block;
  private boolean copy;
  private boolean wrap;
  private boolean separate;

  private CodeControls(CodeBlock block) {
    this.block = block;
  }

  /// Starts with no controls. Enable [#copyButton()], [#wrapButton()] or both.
  public static CodeControls of(CodeBlock block) {
    return new CodeControls(block);
  }

  @Override
  public CodeControls self() {
    return this;
  }

  /// Copies [CodeBlock#source()] through the browser clipboard API, which requires a secure
  /// context.
  public CodeControls copyButton() {
    copy = true;
    return this;
  }

  /// Toggles wrapping, initially following [CodeBlock#wrapped()].
  public CodeControls wrapButton() {
    wrap = true;
    return this;
  }

  /// Places the controls on a separate row above the source instead of in the header.
  public CodeControls separateToolbar() {
    separate = true;
    return this;
  }

  @Override
  DocumentContent expand(DocumentContext context) {
    if (!copy && !wrap) {
      return block;
    }
    context.contributeScript(SCRIPT);
    var target = ElementRef.anonymous();
    var toolbar =
        div()
            .attr("class", "code-toolbar")
            .boolAttr("data-tessera-code-controls")
            .flex()
            .flexWrap()
            .itemsCenter()
            .justifyEnd()
            .gap(Tokens.SPACE_2);
    if (wrap) {
      toolbar.child(
          control("Wrap", target).boolAttr("data-code-wrap").ariaPressed(block.isWrapped()));
    }
    if (copy) {
      toolbar
          .child(control("Copy", target).attr("data-code-copy", block.source()))
          .child(span().boolAttr("data-code-status").ariaLive(AriaLive.POLITE));
    }
    return WidgetBridge.get().codeBlock(block, toolbar, separate, target);
  }

  private static TagElement control(String label, ElementRef target) {
    return Button.of(label)
        .variant(Variant.OUTLINE)
        .size(Size.SM)
        .toTagElement()
        .ariaControls(target);
  }
}
