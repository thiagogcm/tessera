package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.DataTable;
import dev.nthings.tessera.components.TableOrder;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import java.util.function.Consumer;

/// Native sort buttons for a table built with `TableColumns`. Keep the [TableOrder] in application
/// state and build a new table snapshot on each render. A click, Space or Enter requests the next
/// order and schedules a render. The button stays in its column header in both wide and card views.
///
/// ```java
/// var report = columns.table("services", "Service health", readings, order)
///     .stackBelow(CssLength.rem(32));
/// return LiveTable.of(report, next -> order = next);
/// ```
public final class LiveTable extends BuiltinLiveComponent {
  private final DataTable table;
  private final Consumer<TableOrder> onOrder;

  private LiveTable(DataTable table, Consumer<TableOrder> onOrder) {
    this.table = table;
    this.onOrder = onOrder;
  }

  /// Adds controls to the sortable headers. The caller owns the order and can decline a request.
  public static LiveTable of(DataTable table, Consumer<TableOrder> onOrder) {
    return new LiveTable(table, onOrder);
  }

  @Override
  LiveContent expand(LiveContext context) {
    var root = context.root();
    return Live.compose(at ->
        table.sortHeaders((label, next) ->
            at.place(
                LiveElement.of(
                        Elements.button(label)
                            .fontInherit()
                            .textColor(Tokens.TEXT_PRIMARY)
                            .cursor(Cursor.POINTER)
                            .bg(CssColor.transparent())
                            .border(Border.none())
                            .py(Tokens.SPACE_1)
                            .px(Tokens.SPACE_2)
                            .on(State.HOVER, s -> s.underline())
                            .on(State.FOCUS_VISIBLE, s -> s.focusRing(Tokens.ACCENT_PRIMARY)))
                    .onClick(root.update(() -> onOrder.accept(next))))));
  }
}
