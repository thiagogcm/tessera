package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.NumericDom;
import java.util.Objects;
import org.graalvm.webimage.api.JSObject;

/// A browser-native sequence of 32-bit or 64-bit floating point values in a [NumericFrame]. Appends
/// grow the sequence. Reads on a received sequence borrow storage for the callback.
public final class NumericBuffer {
  // Web Image coerces individual Java numbers at each JS call. Stage raw IEEE 754 words locally
  // and cross once per bounded block. Only typed arrays travel between workers and the page.
  private static final int BLOCK_WORDS = 16384;
  private final NumericFrame owner;
  private final int wordsPerValue;
  private final StringBuilder pending = new StringBuilder();
  private JSObject array;
  private int capacity;
  private int size;

  NumericBuffer(NumericFrame owner, JSObject array, boolean filled) {
    this.owner = owner;
    this.array = array;
    capacity = (int) Dom.number(array, "length");
    wordsPerValue = (int) Dom.number(array, "BYTES_PER_ELEMENT") / Character.BYTES;
    size = filled ? capacity : 0;
  }

  /// Reserve room for a known result size without changing its length.
  public NumericBuffer reserve(int length) {
    owner.writable();
    if (length < 0) {
      throw new IllegalArgumentException("Expected a non-negative capacity");
    }
    pending.ensureCapacity(Math.min(length, BLOCK_WORDS / wordsPerValue) * wordsPerValue);
    if (length > capacity) {
      array = NumericDom.grow(array, length);
      capacity = length;
    }
    return this;
  }

  public NumericBuffer add(double value) {
    owner.writable();
    if (size == capacity) {
      reserve(Math.max(8, Math.multiplyExact(2, capacity)));
    }
    if (wordsPerValue == Float.BYTES / Character.BYTES) {
      append(Float.floatToRawIntBits((float) value));
    } else {
      long bits = Double.doubleToRawLongBits(value);
      append((int) bits);
      append((int) (bits >>> 32));
    }
    size++;
    if (pending.length() == BLOCK_WORDS) {
      flush();
    }
    return this;
  }

  /// Append the values in order.
  public NumericBuffer addAll(double... values) {
    owner.writable();
    for (double value : values) {
      add(value);
    }
    return this;
  }

  private void append(int bits) {
    pending.append((char) bits).append((char) (bits >>> 16));
  }

  private void flush() {
    if (!pending.isEmpty()) {
      NumericDom.write(array, size - pending.length() / wordsPerValue, pending.toString());
      pending.setLength(0);
    }
  }

  public int size() {
    owner.readable();
    return size;
  }

  public double get(int index) {
    Objects.checkIndex(index, size());
    flush();
    return NumericDom.read(array, index);
  }

  JSObject view() {
    owner.readable();
    flush();
    return NumericDom.view(array, size);
  }
}
