package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.NumericDom;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Named numerical columns. Use a single column for interleaved values, separate columns for
/// independent series, or [#put] for scalars. Received frames are read-only for the duration of the
/// callback. Copy any readings the application needs to retain.
public final class NumericFrame {
  private final Map<String, NumericBuffer> columns = new HashMap<>();
  private final @Nullable JSObject input;
  private final @Nullable JSObject recycled;
  private boolean valid = true;

  public NumericFrame() {
    this(null, null);
  }

  NumericFrame(@Nullable JSObject input, @Nullable JSObject recycled) {
    this.input = input;
    this.recycled = recycled;
  }

  void readable() {
    if (!valid) {
      throw new IllegalStateException("The numeric frame has been released");
    }
  }

  void writable() {
    readable();
    if (input != null) {
      throw new IllegalStateException("Received frames are read-only");
    }
  }

  private NumericBuffer add(String name, boolean wide) {
    writable();
    Objects.requireNonNull(name);
    if (columns.containsKey(name)) {
      throw new IllegalArgumentException("Duplicate column " + name);
    }
    var buffer = new NumericBuffer(this, NumericDom.storage(recycled, name, wide), false);
    columns.put(name, buffer);
    return buffer;
  }

  /// Create a Float32Array column. Values round to single precision on append.
  public NumericBuffer floats(String name) {
    return add(name, false);
  }

  /// Create a Float64Array column.
  public NumericBuffer doubles(String name) {
    return add(name, true);
  }

  public NumericFrame put(String name, double value) {
    doubles(name).add(value);
    return this;
  }

  public NumericBuffer column(String name) {
    readable();
    var found = columns.get(name);
    if (found == null && input != null) {
      var array = NumericDom.field(input, name);
      if (array != null) {
        found = new NumericBuffer(this, array, true);
        columns.put(name, found);
      }
    }
    if (found == null) {
      throw new IllegalArgumentException("Missing column " + name);
    }
    return found;
  }

  public double value(String name) {
    var values = column(name);
    if (values.size() != 1) {
      throw new IllegalArgumentException("Expected a scalar in " + name);
    }
    return values.get(0);
  }

  JSObject consume() {
    writable();
    var fields = NumericDom.fields();
    columns.forEach((name, buffer) -> NumericDom.put(fields, name, buffer.view()));
    release();
    return fields;
  }

  void release() {
    valid = false;
    columns.clear();
  }
}
