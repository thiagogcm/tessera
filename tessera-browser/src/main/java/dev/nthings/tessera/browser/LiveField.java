package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.WidgetBridge;
import java.util.function.Consumer;

/// A portable field whose control supports live bindings. Application-supplied validity comes from
/// [Field#validation(boolean, String)].
public final class LiveField extends BuiltinLiveComponent implements FluentBuilder<LiveField> {

  private final Field field;
  private final Consumer<LiveElement> bindControl;

  private LiveField(Field field, Consumer<LiveElement> bindControl) {
    this.field = field;
    this.bindControl = bindControl;
  }

  /// Adapts the field's existing control. The binder runs during expansion and can bind its live
  /// properties or register event handlers.
  public static LiveField of(Field field, Consumer<LiveElement> bindControl) {
    return new LiveField(field, bindControl);
  }

  @Override
  public LiveField self() {
    return this;
  }

  @Override
  Content still() {
    return field;
  }

  @Override
  Content expand(LiveContext context) {
    return new WidgetScope(
        WidgetBridge.scope(field),
        _ -> {
          var parts = WidgetBridge.get().field(field);
          var host = LiveElement.of(parts.host());
          var control = LiveElement.of(parts.control());
          bindControl.accept(control);
          var scope = parts.controlScope();
          host.child(scope == null ? control : new WidgetScope(scope, _ -> control));
          var error = parts.error();
          if (error != null) {
            host.child(error);
          }
          return host;
        });
  }
}
