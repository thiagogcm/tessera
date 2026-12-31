package dev.nthings.tessera.image;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/// Inspect container metadata before decoding pixels. ImageIO would otherwise silently use the
/// first frame of an animated PNG and ignore orientation. Only the first TIFF directory describes
/// the main image. Thumbnail directories, other EXIF fields and compressed data are skipped.
final class ImageMetadata {
  private ImageMetadata() {}

  static int orientation(byte[] bytes, String format) {
    var data = ByteBuffer.wrap(bytes);
    if (format.equals("png") && bytes.length >= 8 && data.getLong() == 0x89504E470D0A1A0AL) {
      return png(data);
    }
    if (format.equals("jpeg") && bytes.length >= 2 && data.getShort() == (short) 0xFFD8) {
      return jpeg(data);
    }
    throw new IllegalArgumentException("Expected a static " + format + " image");
  }

  private static int png(ByteBuffer data) {
    int orientation = 1;
    while (data.remaining() >= 12) {
      int length = data.getInt();
      int type = data.getInt();
      if (length < 0 || length > data.remaining() - 4) {
        throw new IllegalArgumentException("Invalid PNG chunk size");
      }
      switch (type) {
        case 0x6163544C ->
            throw new IllegalArgumentException("Animated PNG is unsupported"); // acTL
        case 0x65584966 -> orientation = exif(data.slice(data.position(), length)); // eXIf
        case 0x49454E44 -> { // IEND
          return orientation;
        }
        default -> {}
      }
      data.position(data.position() + length + 4);
    }
    throw new IllegalArgumentException("Incomplete PNG");
  }

  private static int jpeg(ByteBuffer data) {
    int orientation = 1;
    while (data.remaining() >= 2 && data.get() == (byte) 0xFF) {
      int marker = Byte.toUnsignedInt(data.get());
      while (marker == 0xFF && data.hasRemaining()) {
        marker = Byte.toUnsignedInt(data.get());
      }
      if (marker == 0xDA || marker == 0xD9) { // start of scan or end of image
        return orientation;
      }
      if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
        continue;
      }
      int length = data.remaining() >= 2 ? Short.toUnsignedInt(data.getShort()) - 2 : -1;
      if (length < 0 || length > data.remaining()) {
        throw new IllegalArgumentException("Invalid JPEG segment size");
      }
      int offset = data.position();
      if (marker == 0xE1
          && length >= 6
          && data.getInt(offset) == 0x45786966
          && data.getShort(offset + 4) == 0) { // Exif\0\0
        orientation = exif(data.slice(offset + 6, length - 6));
      }
      if (marker == 0xE2 && length >= 4 && data.getInt(offset) == 0x4D504600) { // MPF
        throw new IllegalArgumentException("Multi-picture JPEG is unsupported");
      }
      data.position(offset + length);
    }
    throw new IllegalArgumentException("Incomplete JPEG");
  }

  /// `bytes` without the metadata that does not affect how the image looks: text, dates, camera and
  /// location data, thumbnails and whatever follows the image. Its container must have passed
  /// [#orientation].
  static byte[] strip(byte[] bytes, String format) {
    var stripped = new ByteArrayOutputStream(bytes.length);
    if (format.equals("png")) {
      stripPng(bytes, stripped);
    } else {
      stripJpeg(bytes, stripped);
    }
    return stripped.toByteArray();
  }

  private static void stripPng(byte[] bytes, ByteArrayOutputStream stripped) {
    var data = ByteBuffer.wrap(bytes);
    stripped.write(bytes, 0, 8);
    var offset = 8;
    while (true) {
      var size = data.getInt(offset) + 12;
      var type = data.getInt(offset + 4);
      switch (type) {
        // tEXt, zTXt, iTXt, tIME, eXIf
        case 0x74455874, 0x7A545874, 0x69545874, 0x74494D45, 0x65584966 -> {}
        default -> stripped.write(bytes, offset, size);
      }
      offset += size;
      if (type == 0x49454E44) { // IEND
        return;
      }
    }
  }

  private static void stripJpeg(byte[] bytes, ByteArrayOutputStream stripped) {
    var data = ByteBuffer.wrap(bytes);
    stripped.write(bytes, 0, 2);
    var offset = 2;
    while (offset + 1 < bytes.length) {
      var marker = Byte.toUnsignedInt(bytes[offset + 1]);
      if (bytes[offset] != (byte) 0xFF) { // compressed data
        stripped.write(bytes[offset++]);
        continue;
      }
      if (marker == 0xFF) { // fill byte
        offset++;
        continue;
      }
      // An escaped 0xFF or a restart marker inside compressed data, or a marker without a length.
      if (marker <= 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
        stripped.write(bytes, offset, 2);
        offset += 2;
        continue;
      }
      if (marker == 0xD9 || offset + 4 > bytes.length) { // end of image
        break;
      }
      var size = 2 + Short.toUnsignedInt(data.getShort(offset + 2));
      if (keeps(data, marker, offset + 4)) {
        stripped.write(bytes, offset, Math.min(size, bytes.length - offset));
      }
      offset += size;
    }
    stripped.write(0xFF);
    stripped.write(0xD9);
  }

  /// Whether the JPEG segment of `marker` with its content at `offset` affects how the image looks:
  /// all but comments and application data other than the JFIF, color profile and Adobe segments.
  private static boolean keeps(ByteBuffer data, int marker, int offset) {
    return switch (marker) {
      case 0xE2 -> offset + 4 <= data.limit() && data.getInt(offset) == 0x4943435F; // ICC_
      case 0xE0, 0xEE -> true;
      default -> marker != 0xFE && (marker < 0xE0 || marker > 0xEF);
    };
  }

  private static int exif(ByteBuffer data) {
    if (data.remaining() < 8) {
      throw new IllegalArgumentException("Incomplete EXIF header");
    }
    data.order(
        switch (data.getShort()) {
          case 0x4949 -> ByteOrder.LITTLE_ENDIAN;
          case 0x4D4D -> ByteOrder.BIG_ENDIAN;
          default -> throw new IllegalArgumentException("Invalid EXIF byte order");
        });
    int magic = data.getShort();
    int directory = data.getInt();
    if (magic != 42 || directory < 8 || directory > data.limit() - 2) {
      throw new IllegalArgumentException("Invalid EXIF directory");
    }
    int count = Short.toUnsignedInt(data.getShort(directory));
    int offset = directory + 2;
    if (count > (data.limit() - offset) / 12) {
      throw new IllegalArgumentException("Incomplete EXIF directory");
    }
    for (int i = 0; i < count; i++, offset += 12) {
      if (data.getShort(offset) == 0x0112) { // Orientation: one unsigned short
        int value = data.getShort(offset + 8);
        if (data.getShort(offset + 2) != 3
            || data.getInt(offset + 4) != 1
            || value < 1
            || value > 8) {
          throw new IllegalArgumentException("Invalid EXIF orientation");
        }
        return value;
      }
    }
    return 1;
  }
}
