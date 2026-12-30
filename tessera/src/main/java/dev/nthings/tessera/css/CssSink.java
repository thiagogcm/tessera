package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// Receives the rules of a style in emission order: declarations, and nested rules opened with
/// their prelude and closed after their body. [Declarations] and [ScopeStyle] describe their rules
/// once, to any sink: [Text] serializes them and [Hash] folds them into a structural hash, so equal
/// hashes mean equal text by construction.
///
/// A nested rule reaches the sink only once something is written inside it, so a rule that emits
/// nothing leaves no trace in the text or the hash, and [#isEmpty()] tells whether anything was
/// written at all.
abstract sealed class CssSink permits CssSink.Text, CssSink.Hash, InspectionSink {

  /// Preludes of the innermost rules opened but not yet written, because nothing has been written
  /// inside them yet.
  private final List<String> pending = new ArrayList<>();

  private boolean written;

  /// Writes `name: value`, a property or a custom property.
  final void declaration(String name, String value) {
    flush();
    writeDeclaration(name, value);
  }

  /// Writes a complete group of trusted rules, preserving the enclosing query.
  final void rules(String css) {
    flush();
    writeRules(css);
  }

  private void flush() {
    written = true;
    for (var prelude : pending) {
      writeOpen(prelude);
    }
    pending.clear();
  }

  /// Opens a nested rule with `prelude`, such as `&:hover` or `@starting-style`.
  final void open(String prelude) {
    pending.add(prelude);
  }

  /// Closes the innermost open rule, which leaves no trace if nothing was written inside it.
  final void close() {
    if (pending.isEmpty()) {
      writeClose();
    } else {
      pending.removeLast();
    }
  }

  /// Receives the `@keyframes` rules and the themes a written style uses, whether or not its rule
  /// emits anything.
  void uses(Set<String> keyframes, List<Theme> themes) {}

  /// Whether nothing has been written.
  final boolean isEmpty() {
    return !written;
  }

  abstract void writeDeclaration(String name, String value);

  abstract void writeRules(String css);

  abstract void writeOpen(String prelude);

  abstract void writeClose();

  /// Serializes the rules as minified CSS: `a:1;b:2;&:hover{c:3}`.
  static final class Text extends CssSink {
    private final StringBuilder css = new StringBuilder();

    /// Whether a declaration was the last thing written, so the next item needs a separator.
    private boolean afterDeclaration;

    @Override
    void writeDeclaration(String name, String value) {
      separate().append(name).append(':').append(value);
      afterDeclaration = true;
    }

    @Override
    void writeRules(String rules) {
      separate().append(rules);
      afterDeclaration = false;
    }

    @Override
    void writeOpen(String prelude) {
      separate().append(prelude).append('{');
      afterDeclaration = false;
    }

    @Override
    void writeClose() {
      css.append('}');
      afterDeclaration = false;
    }

    private StringBuilder separate() {
      return afterDeclaration ? css.append(';') : css;
    }

    @Override
    public String toString() {
      return css.toString();
    }
  }

  /// Folds the rules into a 64-bit FNV-1a hash. Each item opens with its kind and each text with
  /// its length, so different rules never fold the same sequence.
  static final class Hash extends CssSink {
    private static final int DECLARATION = 1;
    private static final int OPEN = 2;
    private static final int CLOSE = 3;
    private static final int RULES = 4;

    private final CssAccess.Uses uses;
    private long hash = Fnv1a64.OFFSET_BASIS;
    private boolean verbatim;

    boolean hasVerbatimRules() {
      return verbatim;
    }

    /// A hash that passes what the hashed styles use to `uses`.
    Hash(CssAccess.Uses uses) {
      this.uses = uses;
    }

    @Override
    void uses(Set<String> keyframes, List<Theme> themes) {
      keyframes.forEach(uses::keyframes);
      themes.forEach(uses::theme);
    }

    @Override
    void writeDeclaration(String name, String value) {
      hash = Fnv1a64.updateText(Fnv1a64.updateByte(hash, DECLARATION), name);
      hash = Fnv1a64.updateText(hash, value);
    }

    @Override
    void writeRules(String rules) {
      verbatim = true;
      hash = Fnv1a64.updateText(Fnv1a64.updateByte(hash, RULES), rules);
    }

    @Override
    void writeOpen(String prelude) {
      hash = Fnv1a64.updateText(Fnv1a64.updateByte(hash, OPEN), prelude);
    }

    @Override
    void writeClose() {
      hash = Fnv1a64.updateByte(hash, CLOSE);
    }

    /// The hash of everything written so far.
    long value() {
      return hash;
    }
  }
}
