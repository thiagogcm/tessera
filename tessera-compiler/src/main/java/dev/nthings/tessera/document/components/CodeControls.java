package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.CopyButton;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.WidgetBridge;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Adds optional document controls to a portable [CodeBlock]. Each placement has independent
/// controls. The original listing can still be placed by itself without a script.
public final class CodeControls extends BuiltinDocumentComponent
    implements FluentBuilder<CodeControls> {
  private static final PageScript SCRIPT =
      PageScript.fromResource("tessera-code-controls", CodeControls.class, "code-controls.js");

  private final CodeBlock block;
  private @Nullable Consumer<CopyButton> copy;
  private @Nullable String wrap;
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
    return copyButton(_ -> {});
  }

  /// As [#copyButton()], with `configure` applied to the button, such as to set its labels.
  public CodeControls copyButton(Consumer<CopyButton> configure) {
    copy = configure;
    return this;
  }

  /// Toggles wrapping, initially following [CodeBlock#wrapped()].
  public CodeControls wrapButton() {
    return wrapButton("Wrap");
  }

  /// As [#wrapButton()], with `label` as the text of the button.
  public CodeControls wrapButton(String label) {
    wrap = label;
    return this;
  }

  /// Places the controls on a separate row above the source instead of in the header.
  public CodeControls separateToolbar() {
    separate = true;
    return this;
  }

  @Override
  Content expand(DocumentContext context) {
    if (copy == null && wrap == null) {
      return block;
    }
    var target = ElementRef.anonymous();
    var toolbar = div().attr("class", "code-toolbar").boolAttr("data-tessera-code-controls");
    if (wrap != null) {
      context.contributeScript(SCRIPT);
      toolbar.child(
          control(wrap, target).boolAttr("data-code-wrap").ariaPressed(block.isWrapped()));
    }
    if (copy != null) {
      var button = CopyButton.of(block.source());
      copy.accept(button);
      toolbar.child(button.ariaControls(target));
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
