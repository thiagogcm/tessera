package dev.nthings.site.lab.otlp;

import com.google.protobuf.Descriptors.Descriptor;
import com.google.protobuf.Descriptors.FieldDescriptor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Predicate;

/// The fields of an encoded protobuf message in the order of its bytes, named by its descriptor.
final class WireFields {

  /// One field.
  ///
  /// @param offset where its tag starts
  /// @param bytes its first bytes in hexadecimal: the tag, the length if it has one, and the value
  /// @param more how many bytes follow those
  /// @param depth how many messages are around it
  /// @param folded whether it is a message whose fields are left out
  record Field(
      int offset, String bytes, int more, int depth, String name, String value, boolean folded) {}

  private static final int SHOWN = 10;

  private final byte[] data;
  private final Predicate<byte[]> folds;
  private final List<Field> fields = new ArrayList<>();
  private int at;

  private WireFields(byte[] data, Predicate<byte[]> folds) {
    this.data = data;
    this.folds = folds;
  }

  /// Reads `data`. A message of the type `folding` for which `folds` holds is one field, without
  /// the fields inside it.
  static List<Field> read(
      byte[] data, Descriptor type, Descriptor folding, Predicate<byte[]> folds) {
    var reader = new WireFields(data, folds);
    reader.message(type, folding, data.length, 0);
    return reader.fields;
  }

  private void message(Descriptor type, Descriptor folding, int end, int depth) {
    while (at < end) {
      var start = at;
      var tag = varint();
      var field = type.findFieldByNumber((int) (tag >>> 3));
      var name = field == null ? "field " + (tag >>> 3) : field.getName();
      switch ((int) (tag & 7)) {
        case 0 -> {
          var value = varint();
          add(start, at, depth, name, scalar(field, value), false);
        }
        case 1 -> {
          at += 8;
          add(start, at, depth, name, fixed(field, at - 8), false);
        }
        case 2 -> {
          var length = (int) varint();
          var from = at;
          if (field != null && field.getJavaType() == FieldDescriptor.JavaType.MESSAGE) {
            var inner = field.getMessageType();
            var folded =
                inner.equals(folding)
                    && folds.test(java.util.Arrays.copyOfRange(data, from, from + length));
            add(start, folded ? from + length : from, depth, name, length + " bytes", folded);
            if (folded) {
              at = from + length;
            } else {
              message(inner, folding, from + length, depth + 1);
            }
          } else {
            at = from + length;
            add(start, at, depth, name, text(field, from, length), false);
          }
        }
        case 5 -> {
          at += 4;
          add(start, at, depth, name, Integer.toString(int32(at - 4)), false);
        }
        default -> throw new IllegalArgumentException("Unknown wire type at " + start);
      }
    }
  }

  private void add(int start, int end, int depth, String name, String value, boolean folded) {
    var shown = Math.min(end - start, SHOWN);
    var hex = HexFormat.ofDelimiter(" ").withUpperCase().formatHex(data, start, start + shown);
    fields.add(new Field(start, hex, end - start - shown, depth, name, value, folded));
  }

  private static String scalar(FieldDescriptor field, long value) {
    if (field != null && field.getJavaType() == FieldDescriptor.JavaType.ENUM) {
      var named = field.getEnumType().findValueByNumber((int) value);
      return named == null ? Long.toString(value) : named.getName();
    }
    if (field != null && field.getJavaType() == FieldDescriptor.JavaType.BOOLEAN) {
      return Boolean.toString(value != 0);
    }
    return Long.toString(value);
  }

  private String fixed(FieldDescriptor field, int from) {
    var bits = int32(from) & 0xffffffffL | (long) int32(from + 4) << 32;
    return field != null && field.getJavaType() == FieldDescriptor.JavaType.DOUBLE
        ? Double.toString(Double.longBitsToDouble(bits))
        : Long.toUnsignedString(bits);
  }

  private String text(FieldDescriptor field, int from, int length) {
    return field != null && field.getJavaType() == FieldDescriptor.JavaType.STRING
        ? "\"" + new String(data, from, length, StandardCharsets.UTF_8) + "\""
        : HexFormat.of().formatHex(data, from, from + length);
  }

  private int int32(int from) {
    return data[from] & 0xff
        | (data[from + 1] & 0xff) << 8
        | (data[from + 2] & 0xff) << 16
        | (data[from + 3] & 0xff) << 24;
  }

  private long varint() {
    long value = 0;
    for (var shift = 0; ; shift += 7) {
      var next = data[at++];
      value |= (long) (next & 0x7f) << shift;
      if (next >= 0) {
        return value;
      }
    }
  }
}
