package dev.nthings.tessera.internal.widget;

import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchParts;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchResult;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.WidgetDom;
import dev.nthings.tessera.internal.mount.MountedRoot;
import dev.nthings.tessera.internal.mount.WidgetBinding;
import dev.nthings.tessera.internal.mount.WidgetController;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Filters the results of a search palette and moves focus through them for its live adapter.
public final class SearchController extends WidgetController {
  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern SPACE = Pattern.compile("(?U)\\s+");

  /// The rendered `parts` of the palette.
  public record Binding(SearchParts parts) implements WidgetBinding {

    @Override
    public WidgetController create(JSObject node, MountedRoot root) {
      return new SearchController(node, root, parts);
    }
  }

  /// A resolved result and its normalized search text.
  private record Entry(SearchPalette.Result result, JSObject node, String text) {}

  private final JSObject input;
  private final JSObject empty;
  private List<SearchPalette.Result> results;
  private List<Entry> entries;
  private List<Entry> visible = List.of();
  private @Nullable Entry focusedBeforePatch;

  SearchController(JSObject node, MountedRoot root, SearchParts parts) {
    super(node, root);
    input = root.resolve(parts.input());
    empty = root.resolve(parts.empty());
    results = results(parts);
    entries = entries(parts);
    listen(input, "input", _ -> filter());
    listen(node, "keydown", this::navigate);
    listen(node, "click", this::click);
    filter();
  }

  @Override
  protected void beforePatch() {
    focusedBeforePatch = focusedItem(visible, Entry::node);
  }

  @Override
  protected void update(WidgetBinding binding) {
    var parts = ((Binding) binding).parts();
    var next = results(parts);
    // The patch kept every result and the query.
    if (next.equals(results)) {
      return;
    }
    results = next;
    entries = entries(parts);
    filter();
    // Results match by position, so the focused element can now show another link: focus follows
    // the link, or goes to the first match when it is gone.
    var before = focusToRestore(focusedBeforePatch, Entry::node);
    if (before != null) {
      var same =
          visible.stream().filter(entry -> entry.result().equals(before.result())).findFirst();
      Dom.returnFocus(
          same.isPresent()
              ? same.get().node()
              : visible.isEmpty() ? input : visible.getFirst().node());
    }
  }

  private static List<SearchPalette.Result> results(SearchParts parts) {
    return parts.results().stream().map(SearchResult::result).toList();
  }

  private List<Entry> entries(SearchParts parts) {
    return parts.results().stream()
        .map(result ->
            new Entry(result.result(), root.resolve(result.ref()), normalize(result.searchText())))
        .toList();
  }

  /// Shows the results that match every query term, or the empty status.
  private void filter() {
    var terms =
        Arrays.stream(SPACE.split(normalize(Dom.string(input, "value"))))
            .filter(term -> !term.isEmpty())
            .toList();
    visible = new ArrayList<>();
    for (var entry : entries) {
      var matches = terms.stream().allMatch(entry.text()::contains);
      WidgetDom.hidden(entry.node(), !matches);
      if (matches) {
        visible.add(entry);
      }
    }
    WidgetDom.hidden(empty, !visible.isEmpty());
  }

  private void navigate(JSObject event) {
    if (WidgetDom.skip(event)) {
      return;
    }
    var target = Dom.object(event, "target");
    var fromInput = Dom.same(input, target);
    var current = fromInput ? null : itemAt(visible, Entry::node, target);
    if (!fromInput && current == null) {
      return;
    }
    var key = Dom.string(event, "key");
    switch (key) {
      case "Escape" -> {
        Dom.preventDefault(event);
        WidgetDom.requestClose(node);
      }
      case "Enter" -> {
        if (fromInput) {
          Dom.preventDefault(event);
          if (!visible.isEmpty()) {
            WidgetDom.click(visible.getFirst().node());
          }
        }
      }
      case "ArrowDown", "ArrowUp" -> {
        if (!visible.isEmpty()) {
          Dom.preventDefault(event);
          var forward = key.equals("ArrowDown");
          var next =
              current == null
                  ? (forward ? 0 : visible.size() - 1)
                  : Math.floorMod(visible.indexOf(current) + (forward ? 1 : -1), visible.size());
          Dom.focus(visible.get(next).node());
        }
      }
      default -> {}
    }
  }

  private void click(JSObject event) {
    if (!WidgetDom.skip(event)
        && !Dom.flag(event, "shiftKey")
        && Dom.number(event, "button") == 0
        && itemAt(visible, Entry::node, WidgetDom.closest(event, "a[href]")) != null) {
      WidgetDom.requestClose(node);
    }
  }

  private static String normalize(String input) {
    return MARKS
        .matcher(Normalizer.normalize(input, Normalizer.Form.NFKD))
        .replaceAll("")
        .toLowerCase(Locale.ROOT);
  }
}
