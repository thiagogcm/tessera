package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.DocumentPayload.MountHost;
import dev.nthings.tessera.internal.document.MountAttributes;
import dev.nthings.tessera.internal.engine.LinkedNode;
import java.util.List;
import java.util.Set;

/// Checks where a page places its Wasm mounts and how a press starts them.
final class MountRules {
  // Children of these elements cannot be active div mounts in the parsed document.
  private static final Set<TagName> UNAVAILABLE =
      Set.of(
          HtmlTag.TEMPLATE,
          HtmlTag.TEXTAREA,
          HtmlTag.IFRAME,
          HtmlTag.STYLE,
          HtmlTag.SELECT,
          HtmlTag.OPTION,
          HtmlTag.OPTGROUP,
          HtmlTag.SELECTEDCONTENT);

  private MountRules() {}

  static void check(
      List<LinkedNode<DocumentPayload>> body,
      List<LinkedNode<DocumentPayload>> head,
      DiagnosticSink reporter) {
    visit(body, reporter, false);
    visit(head, reporter, true);
  }

  /// Checks `nodes`, where a mount may be `forbidden`, and returns whether they hold a start button
  /// for the mount around them.
  private static boolean visit(
      List<LinkedNode<DocumentPayload>> nodes, DiagnosticSink reporter, boolean forbidden) {
    var start = false;
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Tag<DocumentPayload> tag -> start |= visit(tag, reporter, forbidden);
        case LinkedNode.Group<DocumentPayload> group ->
            start |= visit(group.children(), reporter, forbidden);
        default -> {}
      }
    }
    return start;
  }

  private static boolean visit(
      LinkedNode.Tag<DocumentPayload> tag, DiagnosticSink reporter, boolean forbidden) {
    var unavailable = UNAVAILABLE.contains(tag.tag());
    if (!(tag.payload() instanceof MountHost(var activation))) {
      var start = visit(tag.children(), reporter, forbidden || unavailable);
      return !unavailable && (start || isStartButton(tag));
    }
    if (forbidden) {
      reporter.report(
          tag.location(),
          "wasm-mount-placement",
          "Wasm mounts must be independent hosts in the body",
          "Place the mount outside the head, other mounts, and elements that cannot contain an active host.");
    }
    if (!visit(tag.children(), reporter, true) && activation == WasmActivation.PRESS) {
      reporter.report(
          tag.location(),
          "wasm-activation",
          "A press-activated Wasm mount needs a start button",
          "Place Documents.wasmStart(label) in the fallback, or choose LOAD or VISIBLE.");
    }
    return false;
  }

  private static boolean isStartButton(LinkedNode.Tag<DocumentPayload> tag) {
    var attributes = tag.attributes();
    return tag.tag() == HtmlTag.BUTTON
        && attributes.containsKey(MountAttributes.START)
        && attributes.containsKey("disabled")
        && "button".equals(attributes.get("type"));
  }
}
