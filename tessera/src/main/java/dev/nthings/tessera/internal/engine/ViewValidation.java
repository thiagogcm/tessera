package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.diagnostic.Spelling;
import dev.nthings.tessera.internal.engine.LinkedNode.RawTag;
import dev.nthings.tessera.internal.engine.LinkedNode.Tag;
import dev.nthings.tessera.internal.engine.LinkedNode.Text;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Shared element, reference and accessibility checks for linked document or mounted content.
public final class ViewValidation {
  private static final Map<String, BuiltinCommand> BUILTIN_COMMANDS =
      Stream.of(BuiltinCommand.values())
          .collect(Collectors.toUnmodifiableMap(BuiltinCommand::wireValue, Function.identity()));

  /// The attributes whose URL must parse and, in a document, name a published target.
  private static final Set<String> LINK_ATTRIBUTES =
      Set.of("href", "src", "poster", "action", "formaction");

  /// Elements that take no grid cell: those never rendered, and a dialog, which leaves the flow.
  private static final Set<HtmlTag> CELLLESS_TAGS =
      Set.of(
          HtmlTag.DATALIST,
          HtmlTag.DIALOG,
          HtmlTag.LINK,
          HtmlTag.META,
          HtmlTag.STYLE,
          HtmlTag.TEMPLATE);

  final Map<String, Tag<?>> elementsById = new HashMap<>();
  final Set<String> labelledControlIds = new HashSet<>();

  /// The ids of trusted HTML, and the names of its anchors, which a fragment can also target.
  private final Set<String> rawTargets = new HashSet<>();

  private final Map<String, Location> links = new LinkedHashMap<>();
  final boolean document;
  private final DiagnosticSink reporter;

  private ViewValidation(boolean document, DiagnosticSink reporter) {
    this.document = document;
    this.reporter = reporter;
  }

  /// Checks a mounted root with the shared element, reference and accessibility rules.
  public static void check(List<? extends LinkedNode<?>> root, DiagnosticSink reporter) {
    new ViewValidation(false, reporter).check(root, List.of());
  }

  /// Checks a whole document: the shared rules, and those a mounted root, which shares its page
  /// with host content, does not have: literal fragment targets, landmark names and heading order.
  public static DocumentLinks checkDocument(
      List<? extends LinkedNode<?>> body,
      List<? extends LinkedNode<?>> head,
      DiagnosticSink reporter) {
    var validation = new ViewValidation(true, reporter);
    validation.check(body, head);
    return new DocumentLinks(validation.links, validation.rawTargets);
  }

  /// What a document needs for checks across pages: the first location of each URL in `outgoing`,
  /// and the fragments that only its trusted HTML answers.
  public record DocumentLinks(Map<String, Location> outgoing, Set<String> rawTargets) {
    public DocumentLinks {
      outgoing = Collections.unmodifiableMap(outgoing);
      rawTargets = Collections.unmodifiableSet(rawTargets);
    }
  }

  private void check(List<? extends LinkedNode<?>> body, List<? extends LinkedNode<?>> head) {
    // Labels, commands and fragments can point ahead. Index the whole tree before checking
    // links, retaining only the elements with attributes for the second pass.
    var attributed = new ArrayList<Tag<?>>();
    var raw = new ArrayList<RawTag>();
    index(body, attributed, raw);
    index(head, attributed, raw);
    attributed.forEach(this::checkTag);
    raw.forEach(this::checkTag);
    NestingRules.check(body, document, reporter);
    AccessibilityRules.check(body, this);
  }

  private void index(
      List<? extends LinkedNode<?>> nodes, List<Tag<?>> attributed, List<RawTag> raw) {
    for (var node : nodes) {
      switch (node) {
        case Text<?> _ -> {}
        case LinkedNode.Special<?> special -> {
          special.rawTags().forEach(this::index);
          raw.addAll(special.rawTags());
        }
        case LinkedNode.Group<?> group -> index(group.children(), attributed, raw);
        case Tag<?> tag -> {
          if (!tag.attributes().isEmpty()) {
            index(tag);
            attributed.add(tag);
          }
          index(tag.children(), attributed, raw);
        }
      }
    }
  }

  private void index(Tag<?> tag) {
    var id = tag.attributes().get("id");
    if (id != null) {
      elementsById.putIfAbsent(id, tag);
    }
    var labelled = tag.attributes().get("for");
    if (tag.tag() == HtmlTag.LABEL && labelled != null) {
      labelledControlIds.add(labelled);
    }
  }

  private void index(RawTag tag) {
    var attributes = tag.attributes();
    var id = attributes.get("id");
    if (id != null) {
      rawTargets.add(id);
    }
    var name = attributes.get("name");
    if (name != null && tag.name().equals("a")) {
      rawTargets.add(name);
    }
    var labelled = attributes.get("for");
    if (labelled != null && tag.name().equals("label")) {
      labelledControlIds.add(labelled);
    }
  }

  /// Checks the links of trusted HTML. Its author may run scripts from it, and may leave the URLs
  /// of other origins as loose as browsers take them.
  private void checkTag(RawTag tag) {
    tag.attributes()
        .forEach((name, value) -> {
          var urls =
              UrlAttributes.isSourceSet(name)
                  ? UrlAttributes.candidates(value).stream()
                      .map(UrlAttributes.Candidate::url)
                      .toList()
                  : LINK_ATTRIBUTES.contains(name) && !value.isBlank()
                      ? List.of(value.strip())
                      : List.<String>of();
          for (var url : urls) {
            var elsewhere = !scheme(url).isEmpty() || url.startsWith("//");
            if (!elsewhere || isUri(url)) {
              checkLink(tag.location(), tag.name().equals("a"), name, url);
            }
          }
        });
  }

  private void checkTag(Tag<?> tag) {
    tag.attributes()
        .forEach((name, value) -> {
          if (UrlAttributes.isSourceSet(name)) {
            for (var candidate : UrlAttributes.candidates(value)) {
              checkScheme(tag, name, candidate.url());
              checkLink(tag.location(), tag.tag() == HtmlTag.A, name, candidate.url());
            }
          } else if (TagData.URL_ATTRIBUTES.contains(name) && !value.isBlank()) {
            checkScheme(tag, name, value);
            if (LINK_ATTRIBUTES.contains(name)) {
              checkLink(tag.location(), tag.tag() == HtmlTag.A, name, value);
            }
          }
        });
    var commandFor = tag.attributes().get("commandfor");
    if (commandFor != null) {
      checkCommand(tag, commandFor);
    }
  }

  private static boolean isUri(String url) {
    try {
      new URI(url);
      return true;
    } catch (URISyntaxException invalid) {
      return false;
    }
  }

  private void checkLink(Location location, boolean anchor, String attribute, String url) {
    URI reference;
    try {
      reference = new URI(url);
    } catch (URISyntaxException invalid) {
      report(
          location,
          "invalid-url",
          "Attribute " + attribute + "=\"" + url + "\" is not a valid URI: " + invalid.getReason(),
          "Correct the URL syntax and percent-encode spaces and literal percent signs.");
      return;
    }
    links.putIfAbsent(url, location);
    if (document
        && anchor
        && url.length() > 1
        && url.startsWith("#")
        && reference.getFragment() != null
        && !elementsById.containsKey(reference.getFragment())
        && !rawTargets.contains(reference.getFragment())
        && !"top".equalsIgnoreCase(reference.getFragment())) {
      report(
          location,
          "missing-fragment",
          "Anchor link href=\"" + url + "\" references a non-existent fragment ID in the document",
          "Use the target element's ElementRef, or correct the fragment to match an existing ID."
              + Spelling.hint("ID", reference.getFragment(), elementsById.keySet()));
    }
  }

  void report(Location location, String rule, String message, String fix) {
    reporter.report(location, rule, message, fix);
  }

  private void checkScheme(Tag<?> tag, String attribute, String url) {
    var scheme = scheme(url);
    if (scheme.equals("javascript")) {
      report(
          tag.location(),
          "script-url",
          "Attribute " + attribute + " holds a javascript: URL, which runs script from markup",
          "Bind a Java handler with the browser module's LiveElement, or contribute a page script"
              + " from document content.");
    } else if (tag.tag() == HtmlTag.IFRAME && attribute.equals("src") && scheme.equals("data")) {
      report(
          tag.location(),
          "script-url",
          "An iframe src holds a data: URL, an inline document that can run script",
          "Load the frame from a published URL instead of embedding its document.");
    }
  }

  private static String scheme(String url) {
    var scheme = new StringBuilder();
    for (var index = 0; index < url.length(); index++) {
      var character = url.charAt(index);
      if (character == ':') {
        return scheme.toString();
      }
      if (character <= ' ') {
        if (scheme.isEmpty() || character == '\t' || character == '\n' || character == '\r') {
          continue;
        }
        return "";
      }
      if (!(Character.isLetterOrDigit(character)
          || character == '+'
          || character == '-'
          || character == '.')) {
        return "";
      }
      scheme.append(Character.toLowerCase(character));
    }
    return "";
  }

  /// Checks an `<img>` while its authored declarations are at hand.
  static void checkImage(
      ViewNode.Tag<?> image,
      Declarations style,
      boolean unknownDimensions,
      DiagnosticSink reporter) {
    var attrs = image.attributes();
    var location = image.location();
    var alt = attrs.get("alt");
    if (alt == null) {
      reporter.report(
          location,
          "image-alt",
          "<img> element is missing a required 'alt' attribute",
          "Provide descriptive alt text, or mark the image as decorative with empty alt text and presentation semantics.");
    } else if (alt.isEmpty()
        && !"presentation".equals(attrs.get("role"))
        && !"true".equals(attrs.get("aria-hidden"))) {
      reporter.report(
          location,
          "decorative-image",
          "Decorative <img> with empty alt=\"\" must declare role=\"presentation\" or aria-hidden=\"true\"",
          "Add role=\"presentation\" or aria-hidden=\"true\", or provide descriptive alt text.");
    }
    var hasWidthAndHeight = attrs.containsKey("width") && attrs.containsKey("height");
    if (!hasWidthAndHeight && !unknownDimensions && !CssAccess.get().hasAspectRatio(style)) {
      reporter.report(
          location,
          "image-dimensions",
          "<img> element with src=\""
              + attrs.getOrDefault("src", "")
              + "\" must declare both 'width' and 'height' attributes or a CSS 'aspect-ratio' to"
              + " prevent Cumulative Layout Shift (CLS)",
          "Set .dimensions(width, height) or a CSS aspect-ratio to reserve the image's layout"
              + " space, or call .unknownDimensions() when intrinsic dimensions are unavailable.");
    }
    if (CssAccess.get().hasGeneratedBox(style)) {
      reporter.report(
          location,
          "image-generated-box",
          "<img> has ::before or ::after styles, but browsers generate no such boxes for a loaded"
              + " image, so nothing is painted",
          "Put the image in an element such as div() and apply .before(...), .after(...),"
              + " Layout.backdrop(...) or Layout.overlay(...) to that element.");
    }
  }

  /// Checks a `<picture>`, given the images `stretched` to a fixed ratio by their styles. The
  /// browser applies the styles of its `<img>` to the file of every `<source>`.
  static <M> void checkPicture(
      ViewNode.Tag<M> picture, Set<ViewNode.Tag<M>> stretched, DiagnosticSink reporter) {
    if (hasChild(picture.children(), tag -> tag.tag() == HtmlTag.SOURCE)
        && hasChild(picture.children(), stretched::contains)) {
      reporter.report(
          picture.location(),
          "picture-ratio",
          "The <img> of a <picture> with sources has a fixed CSS 'aspect-ratio', so the browser"
              + " stretches every source that has another ratio",
          "Set .dimensions(width, height) on the fallback image instead, so each source keeps its"
              + " own ratio, or crop all of them to the ratio with .objectFit(ObjectFit.COVER).");
    }
  }

  /// Whether a child element among `nodes`, looking through groups, matches `test`.
  private static <M> boolean hasChild(List<ViewNode<M>> nodes, Predicate<ViewNode.Tag<M>> test) {
    return nodes.stream()
        .anyMatch(node ->
            switch (node) {
              case ViewNode.Tag<M> tag -> test.test(tag);
              case ViewNode.Group<M> group -> hasChild(group.children(), test);
              default -> false;
            });
  }

  /// Checks a direct child of a content frame while its authored declarations are at hand. A child
  /// that the browser does not render, or renders in the top layer, takes no grid cell.
  static void checkFrameChild(ViewNode.Tag<?> child, Declarations style, DiagnosticSink reporter) {
    var attrs = child.attributes();
    if (child.tag() instanceof HtmlTag tag && CELLLESS_TAGS.contains(tag)
        || attrs.containsKey("hidden")
        || attrs.containsKey("popover")
        || !CssAccess.get().needsColumn(style)) {
      return;
    }
    reporter.report(
        child.location(),
        "frame-placement",
        "<"
            + child.tag().tagName()
            + "> is a direct child of a content frame without a placement, so the browser puts it in"
            + " the next free column, usually a gutter",
        "Add a placement from the same frame, such as .styles(frame.content()), to this element or"
            + " to an element around it.");
  }

  /// Checks text whose parent is the content frame at `frame`, if any. The browser wraps such text
  /// in a grid item that no style can place.
  static void checkFrameText(String text, @Nullable Location frame, DiagnosticSink reporter) {
    if (frame != null && !text.isBlank()) {
      reporter.report(
          frame,
          "frame-placement",
          "Text sits directly in a content frame, where it cannot have a placement",
          "Wrap the text in an element with a placement, such as p().styles(frame.content()).");
    }
  }

  private void checkCommand(Tag<?> source, String targetId) {
    var target = elementsById.get(targetId);
    if (target == null && rawTargets.contains(targetId)) {
      return;
    }
    if (target == null) {
      report(
          source.location(),
          "missing-command-target",
          "Invoker attribute commandfor=\""
              + targetId
              + "\" references a non-existent target ID in the document",
          "Bind an ElementRef on the target and pass that reference to .command(...).");
      return;
    }
    var command = source.attributes().get("command");
    if (command == null) {
      return;
    }
    var builtin = BUILTIN_COMMANDS.get(command.toLowerCase(Locale.ROOT));
    if (builtin == null) {
      return; // Custom and platform commands are outside Tessera's built-in set.
    }
    var requirement =
        switch (builtin) {
          case SHOW_MODAL, CLOSE, REQUEST_CLOSE ->
              target.tag() == HtmlTag.DIALOG ? null : "a <dialog> element";
          case TOGGLE_POPOVER, SHOW_POPOVER, HIDE_POPOVER ->
              target.attributes().containsKey("popover")
                  ? null
                  : "an element with a popover attribute";
        };
    if (requirement != null) {
      report(
          source.location(),
          "incompatible-command-target",
          "Command \""
              + command
              + "\" targets <"
              + target.tag().tagName()
              + "> with ID \""
              + targetId
              + "\" but requires "
              + requirement,
          "Point this command at "
              + requirement
              + ", or choose a command compatible with the target.");
    }
  }

  boolean hasAuthorName(Tag<?> tag) {
    var attrs = tag.attributes();
    return tag.unresolvedLabel()
        || isNonBlank(attrs.get("aria-label"))
        || isNonBlank(attrs.get("title"))
        || isNamedBy(attrs.get("aria-labelledby"));
  }

  /// Whether one of the space-separated `ids` supplies a name. An element outside the checked
  /// content, or one whose text comes from the reader or a script, may do so.
  private boolean isNamedBy(@Nullable String ids) {
    return ids != null
        && Stream.of(ids.strip().split("\\s+"))
            .filter(id -> !id.isEmpty())
            .anyMatch(id -> {
              var label = elementsById.get(id);
              return label == null || mayHaveText(label);
            });
  }

  private static boolean mayHaveText(Tag<?> label) {
    var attrs = label.attributes();
    return !(label.tag() instanceof HtmlTag html)
        || html == HtmlTag.INPUT
        || html == HtmlTag.SELECT
        || html == HtmlTag.TEXTAREA
        || html == HtmlTag.OUTPUT
        || hasAriaName(label)
        || isNonBlank(attrs.get("title"))
        || isNonBlank(attrs.get("alt"))
        || containsReadableText(label.children());
  }

  /// Whether `tag` declares an ARIA name, which gives a form or section a landmark role.
  static boolean hasAriaName(Tag<?> tag) {
    var attrs = tag.attributes();
    return tag.unresolvedLabel()
        || isNonBlank(attrs.get("aria-label"))
        || isNonBlank(attrs.get("aria-labelledby"));
  }

  static boolean containsReadableText(List<? extends LinkedNode<?>> children) {
    for (var child : children) {
      var found =
          switch (child) {
            case Text(var text) -> !text.isBlank();
            case LinkedNode.Special<?> special -> special.readable();
            case LinkedNode.Group<?> group -> containsReadableText(group.children());
            case Tag<?> nested ->
                !hiddenFromAssistiveTechnology(nested)
                    && ((nested.tag() == HtmlTag.IMG && isNonBlank(nested.attributes().get("alt")))
                        || hasAriaName(nested)
                        || containsReadableText(nested.children()));
          };
      if (found) {
        return true;
      }
    }
    return false;
  }

  private static boolean hiddenFromAssistiveTechnology(Tag<?> tag) {
    var attrs = tag.attributes();
    return "true".equals(attrs.get("aria-hidden")) || attrs.containsKey("hidden");
  }

  static boolean isNonBlank(@Nullable String value) {
    return value != null && !value.isBlank();
  }
}
