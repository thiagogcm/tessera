package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.PublicationSizes;
import dev.nthings.tessera.compiler.PublicationSizes.Bundle;
import dev.nthings.tessera.compiler.PublicationSizes.Embedded;
import dev.nthings.tessera.compiler.PublicationSizes.File;
import dev.nthings.tessera.compiler.PublicationSizes.Kind;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.document.WasmActivation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Collects sizes only for a measured compilation. Each route has its own counters during parallel
/// preparation and painting. Merge in declaration order once the pages are complete.
public final class SizeMeter {
  private final List<File> files = new ArrayList<>();
  private final List<Embedded> embedded = new ArrayList<>();
  private final List<Bundle> bundles = new ArrayList<>();
  private long htmlBytes;

  public static final class PageSizes {
    private final @Nullable String path;
    private final List<Embedded> embedded = new ArrayList<>();
    private final Map<Entry, EnumSet<WasmActivation>> triggers = new LinkedHashMap<>();

    private record Entry(String bootstrap, String launcher, String image) {}

    PageSizes(@Nullable PageAddress address) {
      path = address == null ? null : address.outputPath().value();
    }

    void mount(Asset bootstrap, Asset launcher, Asset image, WasmActivation activation) {
      var entry =
          new Entry(bootstrap.path().value(), launcher.path().value(), image.path().value());
      triggers.computeIfAbsent(entry, _ -> EnumSet.noneOf(WasmActivation.class)).add(activation);
    }

    // Script and style escaping inserts only ASCII backslashes. A generated stylesheet
    // also starts with a line feed. Each added character contributes one UTF-8 byte.
    void text(Kind kind, String name, String source, int emittedChars) {
      var original = utf8Length(source);
      var bytes = original + emittedChars - source.length();
      embedded.add(new Embedded(path, kind, name, bytes, original));
    }

    void compressed(Asset asset, int base64Length) {
      var kind = asset.contentType().equals("application/wasm") ? Kind.WASM : Kind.SCRIPT;
      embedded.add(
          new Embedded(path, kind, asset.path().value(), base64Length, asset.byteLength()));
    }
  }

  public void add(PreparedPage prepared, String html) {
    var page = Objects.requireNonNull(prepared.sizes());
    var bytes = utf8Length(html);
    htmlBytes += bytes;
    files.add(new File(page.path, bytes, true));
    embedded.addAll(page.embedded);
    page.triggers.forEach((entry, triggers) ->
        bundles.add(
            new Bundle(
                page.path,
                entry.bootstrap(),
                entry.launcher(),
                entry.image(),
                triggers.contains(WasmActivation.LOAD)
                    ? List.of(WasmActivation.LOAD)
                    : List.copyOf(triggers))));
  }

  public PublicationSizes report(Collection<Asset> assets) {
    long externalBytes = 0;
    for (var asset : assets) {
      files.add(new File(asset.path().value(), asset.byteLength(), false));
      externalBytes += asset.byteLength();
    }
    files.sort(
        Comparator.comparingLong(File::bytes)
            .reversed()
            .thenComparing(file -> Objects.requireNonNullElse(file.path(), "")));
    embedded.sort(Comparator.comparingLong(Embedded::bytes).reversed());
    return new PublicationSizes(
        htmlBytes, externalBytes, htmlBytes + externalBytes, files, embedded, bundles);
  }

  // Match String.getBytes(UTF_8), including its one-byte replacement for an unpaired surrogate,
  // without allocating another copy of a multi-megabyte inline document.
  private static long utf8Length(String text) {
    long bytes = 0;
    for (int i = 0; i < text.length(); i++) {
      var c = text.charAt(i);
      if (c < 0x80) {
        bytes++;
      } else if (c < 0x800) {
        bytes += 2;
      } else if (!Character.isSurrogate(c)) {
        bytes += 3;
      } else if (i + 1 < text.length() && Character.isSurrogatePair(c, text.charAt(i + 1))) {
        bytes += 4;
        i++;
      } else {
        bytes++;
      }
    }
    return bytes;
  }
}
