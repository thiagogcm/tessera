package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.NumericDom;
import java.util.Objects;
import org.graalvm.webimage.api.JSObject;

/// A browser-native sequence of 32-bit or 64-bit floating point values in a [NumericFrame]. Appends
/// grow the sequence. Reads on a received sequence borrow storage for the callback.
public final class NumericBuffer {
  private final NumericFrame owner;
  private JSObject array;
  private int capacity;
  private int size;

  NumericBuffer(NumericFrame owner, JSObject array, boolean filled) {
    this.owner = owner;
    this.array = array;
    capacity = (int) Dom.number(array, "length");
    size = filled ? capacity : 0;
  }

  /// Reserve room for a known result size without changing its length.
  public NumericBuffer reserve(int length) {
    owner.writable();
    if (length < 0) {
      throw new IllegalArgumentException("Expected a non-negative capacity");
    }
    if (length > capacity) {
      array = NumericDom.grow(array, length);
      capacity = length;
    }
    return this;
  }

  private void extend(int count) {
    owner.writable();
    if (count > capacity - size) {
      reserve(Math.max(8, Math.multiplyExact(2, capacity)));
    }
  }

  public NumericBuffer add(double value) {
    extend(1);
    NumericDom.write(array, size++, value);
    return this;
  }

  /// Append three consecutive values in one crossing of the Web Image boundary.
  public NumericBuffer add(double a, double b, double c) {
    extend(3);
    NumericDom.write(array, size, a, b, c);
    size += 3;
    return this;
  }

  public int size() {
    owner.readable();
    return size;
  }

  public double get(int index) {
    Objects.checkIndex(index, size());
    return NumericDom.read(array, index);
  }

  JSObject view() {
    return NumericDom.view(array, size());
  }
}
