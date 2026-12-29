package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.InstanceCreator;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import dev.nthings.tessera.site.CompiledSite;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

/// Transfer only compiled output from the short-lived site JVM, including redirects, headers and
/// binary resources. The preview process never loads application classes.
final class PreviewSnapshot {
  private PreviewSnapshot() {}

  private static final Gson CODEC =
      new GsonBuilder()
          .registerTypeAdapter(
              SequencedMap.class, (InstanceCreator<SequencedMap<?, ?>>) _ -> new LinkedHashMap<>())
          .registerTypeAdapter(byte[].class, new Binary())
          .disableHtmlEscaping()
          .create();

  private static final class Binary extends TypeAdapter<byte[]> {
    @Override
    public void write(JsonWriter out, byte[] data) throws IOException {
      out.value(Base64.getEncoder().encodeToString(data));
    }

    @Override
    public byte[] read(JsonReader in) throws IOException {
      return Base64.getDecoder().decode(in.nextString());
    }
  }

  static Reply write(Path destination, CompiledSite site) {
    try (var writer = Files.newBufferedWriter(destination)) {
      CODEC.toJson(site, writer);
      return Reply.text("Snapshot compiled");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static CompiledSite read(Path source) throws IOException {
    try (var reader = Files.newBufferedReader(source)) {
      return CODEC.fromJson(reader, CompiledSite.class);
    }
  }
}
