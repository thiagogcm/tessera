package dev.nthings.site.lab.search;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.IOContext;

/// The files of an index in one array of bytes, which a page can download.
final class Archive {
  private Archive() {}

  static byte[] pack(Directory index) throws IOException {
    var bytes = new ByteArrayOutputStream();
    var out = new DataOutputStream(bytes);
    var names = index.listAll();
    out.writeInt(names.length);
    for (var name : names) {
      try (var in = index.openInput(name, IOContext.READONCE)) {
        var file = new byte[Math.toIntExact(in.length())];
        in.readBytes(file, 0, file.length);
        out.writeUTF(name);
        out.writeInt(file.length);
        out.write(file);
      }
    }
    return bytes.toByteArray();
  }

  static Directory unpack(byte[] bytes) throws IOException {
    var index = new ByteBuffersDirectory();
    var in = new DataInputStream(new ByteArrayInputStream(bytes));
    for (var left = in.readInt(); left > 0; left--) {
      try (var out = index.createOutput(in.readUTF(), IOContext.DEFAULT)) {
        var file = in.readNBytes(in.readInt());
        out.writeBytes(file, file.length);
      }
    }
    return index;
  }
}
