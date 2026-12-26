package dev.nthings.site.lab.search;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.lucene.store.BaseDirectory;
import org.apache.lucene.store.ChecksumIndexInput;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.IOContext;
import org.apache.lucene.store.IndexInput;
import org.apache.lucene.store.IndexOutput;
import org.apache.lucene.store.NoLockFactory;
import org.apache.lucene.store.RandomAccessInput;

/// The files of a finished index in one array of bytes, which a page can download. Lucene reads
/// them from there. Its own directories compute checksums with [java.util.zip.CRC32], which does
/// not work in the browser.
final class Archive extends BaseDirectory {
  private final Map<String, byte[]> files = new TreeMap<>();

  Archive(byte[] bytes) throws IOException {
    super(NoLockFactory.INSTANCE);
    var in = new DataInputStream(new ByteArrayInputStream(bytes));
    for (var left = in.readInt(); left > 0; left--) {
      var name = in.readUTF();
      files.put(name, in.readNBytes(in.readInt()));
    }
  }

  static byte[] of(Directory index) throws IOException {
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

  private byte[] file(String name) throws FileNotFoundException {
    var file = files.get(name);
    if (file == null) {
      throw new FileNotFoundException(name);
    }
    return file;
  }

  @Override
  public String[] listAll() {
    return files.keySet().toArray(String[]::new);
  }

  @Override
  public long fileLength(String name) throws IOException {
    return file(name).length;
  }

  @Override
  public IndexInput openInput(String name, IOContext context) throws IOException {
    var file = file(name);
    return new Input(name, file, 0, file.length);
  }

  @Override
  public ChecksumIndexInput openChecksumInput(String name) throws IOException {
    return new Checked(openInput(name, IOContext.READONCE));
  }

  @Override
  public Set<String> getPendingDeletions() {
    return Set.of();
  }

  @Override
  public void close() {}

  // --- What only a writer needs -------------------------------------------------------------

  private static UnsupportedOperationException finished() {
    return new UnsupportedOperationException("The index is finished");
  }

  @Override
  public IndexOutput createOutput(String name, IOContext context) {
    throw finished();
  }

  @Override
  public IndexOutput createTempOutput(String prefix, String suffix, IOContext context) {
    throw finished();
  }

  @Override
  public void deleteFile(String name) {
    throw finished();
  }

  @Override
  public void rename(String source, String target) {
    throw finished();
  }

  @Override
  public void sync(Collection<String> names) {
    throw finished();
  }

  @Override
  public void syncMetaData() {
    throw finished();
  }

  /// A part of a file. Lucene writes numbers with their low byte first.
  private static final class Input extends IndexInput implements RandomAccessInput {
    private final byte[] file;
    private final int start;
    private final int length;
    private int at;

    Input(String name, byte[] file, int start, int length) {
      super(name);
      this.file = file;
      this.start = start;
      this.length = length;
    }

    @Override
    public byte readByte() {
      return file[start + at++];
    }

    @Override
    public void readBytes(byte[] target, int offset, int count) {
      System.arraycopy(file, start + at, target, offset, count);
      at += count;
    }

    @Override
    public byte readByte(long position) {
      return file[start + (int) position];
    }

    @Override
    public short readShort(long position) {
      return (short)
          (Byte.toUnsignedInt(readByte(position))
              | Byte.toUnsignedInt(readByte(position + 1)) << 8);
    }

    @Override
    public int readInt(long position) {
      return Short.toUnsignedInt(readShort(position)) | readShort(position + 2) << 16;
    }

    @Override
    public long readLong(long position) {
      return Integer.toUnsignedLong(readInt(position)) | (long) readInt(position + 4) << 32;
    }

    @Override
    public long getFilePointer() {
      return at;
    }

    @Override
    public void seek(long position) {
      at = (int) position;
    }

    @Override
    public long length() {
      return length;
    }

    @Override
    public IndexInput slice(String name, long offset, long length) {
      return new Input(name, file, start + (int) offset, (int) length);
    }

    @Override
    public void close() {}
  }

  /// A file whose bytes are summed as they are read, with the CRC-32 that Lucene writes at the end
  /// of each file.
  private static final class Checked extends ChecksumIndexInput {
    private static final int POLYNOMIAL = 0xEDB88320;
    private static final int[] TABLE = new int[256];

    static {
      for (var value = 0; value < TABLE.length; value++) {
        var sum = value;
        for (var bit = 0; bit < 8; bit++) {
          sum = (sum & 1) == 0 ? sum >>> 1 : sum >>> 1 ^ POLYNOMIAL;
        }
        TABLE[value] = sum;
      }
    }

    private final IndexInput in;
    private int sum = -1;

    Checked(IndexInput in) {
      super(in.toString());
      this.in = in;
    }

    private void add(byte value) {
      sum = TABLE[(sum ^ value) & 0xFF] ^ sum >>> 8;
    }

    @Override
    public byte readByte() throws IOException {
      var value = in.readByte();
      add(value);
      return value;
    }

    @Override
    public void readBytes(byte[] target, int offset, int count) throws IOException {
      in.readBytes(target, offset, count);
      for (var i = 0; i < count; i++) {
        add(target[offset + i]);
      }
    }

    @Override
    public long getChecksum() {
      return Integer.toUnsignedLong(~sum);
    }

    @Override
    public long getFilePointer() {
      return in.getFilePointer();
    }

    @Override
    public long length() {
      return in.length();
    }

    @Override
    public IndexInput slice(String name, long offset, long length) throws IOException {
      return in.slice(name, offset, length);
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }
}
