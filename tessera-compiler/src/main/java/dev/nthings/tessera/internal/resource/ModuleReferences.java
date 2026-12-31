package dev.nthings.tessera.internal.resource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Finds where an ES module names other files: static and dynamic imports, and `new URL("file",
/// import.meta.url)`. It reads tokens, not the grammar, so it tells code from strings, comments,
/// templates and regular expressions without a full JavaScript parser.
final class ModuleReferences {

  enum Kind {
    /// A literal module specifier of an `import` or `export ... from`.
    IMPORT,
    /// A literal dynamic import.
    DYNAMIC,
    /// A literal URL resolved against `import.meta.url`.
    FILE,
    /// A nonliteral import or URL argument.
    COMPUTED,
    COMPUTED_URL,
    /// Other uses of the module's own URL and resolver.
    META_URL,
    RESOLVE
  }

  private static final Pattern SCHEME = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:");

  /// Offsets delimit the literal including quotes, or the unsupported expression for a diagnostic.
  record Reference(Kind kind, String specifier, int start, int end) {
    /// Whether the specifier is a whole URL, such as `https:` or `data:`.
    boolean absolute() {
      return SCHEME.matcher(specifier).lookingAt();
    }

    /// Whether the specifier is an import path from its importer, not a name.
    boolean relative() {
      return specifier.startsWith("./") || specifier.startsWith("../");
    }
  }

  private enum Type {
    WORD,
    STRING,
    PUNCTUATOR,
    VALUE
  }

  /// `operand` is whether the token ends an expression, so a following `/` divides.
  private record Token(Type type, String text, int start, int end, boolean operand) {
    boolean is(String expected) {
      return (type == Type.WORD || type == Type.PUNCTUATOR) && text.equals(expected);
    }
  }

  /// An open bracket: `$` for a template substitution. `operand` is what its closing token ends,
  /// and `members` whether it holds the members of a class or an object.
  private record Open(char bracket, int start, boolean operand, boolean members) {}

  /// Keywords an expression follows.
  private static final Set<String> BEFORE_EXPRESSION =
      Set.of(
          "await",
          "case",
          "delete",
          "do",
          "else",
          "extends",
          "default",
          "in",
          "instanceof",
          "new",
          "of",
          "return",
          "throw",
          "typeof",
          "void",
          "yield");

  /// Keywords whose parenthesized head a statement follows.
  private static final Set<String> BEFORE_STATEMENT = Set.of("if", "while", "for", "with");

  private static final Set<String> BEFORE_BLOCK = Set.of("do", "else");

  private static final Token END = new Token(Type.PUNCTUATOR, "", 0, 0, false);

  private final String source;
  private final List<Token> tokens = new ArrayList<>();
  private final Deque<Open> open = new ArrayDeque<>();

  /// The indexes of the words directly inside a class body or an object.
  private final Set<Integer> members = new HashSet<>();

  private int position;

  private ModuleReferences(String source) {
    this.source = source;
  }

  /// The references of the module `source`, in order.
  static List<Reference> of(String source) {
    var scanner = new ModuleReferences(source);
    scanner.tokenize();
    return scanner.references();
  }

  private List<Reference> references() {
    var references = new ArrayList<Reference>();
    for (var index = 0; index < tokens.size(); index++) {
      if (token(index - 1).is(".") || token(index - 1).is("#")) {
        continue;
      }
      if (token(index).is("import")) {
        references.addAll(importAt(index));
      } else if (token(index).is("export")
          && (token(index + 1).is("*") || token(index + 1).is("{"))) {
        references.addAll(source(index + 1));
      }
    }
    return references;
  }

  private List<Reference> importAt(int index) {
    var next = token(index + 1);
    if (next.is("(")) {
      var specifier = token(index + 2);
      var after = token(index + 3);
      if (specifier.type() == Type.STRING && (after.is(")") || after.is(","))) {
        return List.of(literal(Kind.DYNAMIC, specifier));
      }
      var close = closing(index + 1);
      return methodBody(index, close)
          ? List.of()
          : List.of(expression(Kind.COMPUTED, index, close));
    }
    if (!next.is(".")) {
      return next.type() == Type.STRING ? List.of(literal(Kind.IMPORT, next)) : source(index + 1);
    }
    // import.meta.url and import.meta["url"] name the same browser property.
    var at = index + 3;
    if (token(at).is("?") && token(at + 1).is(".")) {
      at += 2;
    } else if (token(at).is(".")) {
      at++;
    }
    String property;
    if (token(at).is("[") && token(at + 1).type() == Type.STRING && token(at + 2).is("]")) {
      property = token(at + 1).text();
      at += 3;
    } else {
      property = token(at++).text();
    }
    if (property.equals("resolve")) {
      return List.of(expression(Kind.RESOLVE, index, token(at).is("(") ? closing(at) : at - 1));
    }
    if (!property.equals("url")) {
      return List.of();
    }
    var close = token(at).is(",") ? at + 1 : at;
    if (token(close).is(")") && token(index - 1).is(",")) {
      var open = opening(index - 1);
      if (token(open - 1).is("URL") && token(open - 2).is("new")) {
        var value = token(open + 1);
        return List.of(
            open == index - 3 && value.type() == Type.STRING
                ? literal(Kind.FILE, value)
                : expression(Kind.COMPUTED_URL, open - 2, close));
      }
    }
    return List.of(expression(Kind.META_URL, index, at - 1));
  }

  private int opening(int comma) {
    var depth = 0;
    for (var at = comma - 1; at >= 0; at--) {
      if (token(at).is(")")) {
        depth++;
      } else if (token(at).is("(") && depth-- == 0) {
        return at;
      }
    }
    return -1;
  }

  /// The index of the `)` that closes the `(` at `open`, or `open` if nothing does.
  private int closing(int open) {
    var depth = 0;
    for (var at = open; at < tokens.size(); at++) {
      if (token(at).is("(")) {
        depth++;
      } else if (token(at).is(")") && --depth == 0) {
        return at;
      }
    }
    return open;
  }

  private Reference expression(Kind kind, int first, int last) {
    return new Reference(kind, "", token(first).start(), token(last).end());
  }

  /// Whether the word at `index` names a method, whose body follows the `)` at `close`. In a
  /// statement, a block may follow a call that ends without a semicolon.
  private boolean methodBody(int index, int close) {
    return members.contains(index) && token(close + 1).is("{");
  }

  /// The specifier after the `from` that ends the import or export clause starting at `index`. An
  /// export list without `from` names no module.
  private List<Reference> source(int index) {
    for (var at = index; at < tokens.size() && !token(at).is(";"); at++) {
      if (token(at).is("from") && token(at + 1).type() == Type.STRING) {
        return List.of(literal(Kind.IMPORT, token(at + 1)));
      }
      if (token(at).is("}") && !token(at + 1).is("from")) {
        return List.of();
      }
    }
    return List.of();
  }

  private static Reference literal(Kind kind, Token token) {
    return new Reference(kind, token.text(), token.start(), token.end());
  }

  private Token token(int index) {
    return index >= 0 && index < tokens.size() ? tokens.get(index) : END;
  }

  private void tokenize() {
    while (position < source.length()) {
      var start = position;
      var current = source.charAt(position);
      if (Character.isWhitespace(current) || current == '\uFEFF' || current == '\u00A0') {
        position++;
      } else if (source.startsWith("//", position)) {
        while (position < source.length() && !lineBreak(source.charAt(position))) {
          position++;
        }
      } else if (source.startsWith("/*", position)) {
        var close = source.indexOf("*/", position + 2);
        position = close < 0 ? source.length() : close + 2;
      } else if (current == '"' || current == '\'') {
        skipUntil(current);
        add(Type.STRING, source.substring(start + 1, Math.max(start + 1, position - 1)), start);
      } else if (current == '`') {
        position++;
        template(start, false);
      } else if (current == '/' && !token(tokens.size() - 1).operand()) {
        regularExpression();
        add(Type.VALUE, "", start);
      } else if (Character.isDigit(current)) {
        while (position < source.length()
            && (word(source.charAt(position)) || source.charAt(position) == '.')) {
          position++;
        }
        add(Type.VALUE, "", start);
      } else if (word(current)) {
        while (position < source.length() && word(source.charAt(position))) {
          position++;
        }
        add(Type.WORD, source.substring(start, position), start);
      } else {
        punctuator(current);
      }
    }
  }

  private static boolean word(char value) {
    return Character.isUnicodeIdentifierPart(value) || value == '$' || value == '\\';
  }

  private void punctuator(char current) {
    var start = position;
    var previous = token(tokens.size() - 1);
    switch (current) {
      case '(' ->
          open.push(
              new Open(
                  '(',
                  start,
                  !(BEFORE_STATEMENT.contains(previous.text())
                      && previous.type() == Type.WORD
                      && !token(tokens.size() - 2).is(".")),
                  false));
      case '{' -> {
        var object = !startsBlock(previous);
        open.push(new Open('{', start, object, object || startsClass()));
      }
      case ')' -> {
        close(start, open.poll());
        return;
      }
      case '}' -> {
        var opened = open.poll();
        if (opened != null && opened.bracket() == '$') {
          position++;
          template(opened.start(), true);
        } else {
          close(start, opened);
        }
        return;
      }
      default -> {}
    }
    for (var pair : List.of("++", "--", "=>")) {
      if (source.startsWith(pair, position)) {
        position += 2;
        // A postfix operator ends an operand; a prefix one never precedes a division.
        tokens.add(new Token(Type.PUNCTUATOR, pair, start, position, !pair.equals("=>")));
        return;
      }
    }
    position++;
    tokens.add(
        new Token(Type.PUNCTUATOR, String.valueOf(current), start, position, current == ']'));
  }

  private void close(int start, @Nullable Open opened) {
    position++;
    tokens.add(
        new Token(
            Type.PUNCTUATOR,
            source.substring(start, position),
            start,
            position,
            opened == null || opened.operand()));
  }

  /// Whether a `{` after `previous` opens a block or a class body rather than an object.
  private static boolean startsBlock(Token previous) {
    return switch (previous.type()) {
      case WORD ->
          BEFORE_BLOCK.contains(previous.text()) || !BEFORE_EXPRESSION.contains(previous.text());
      case PUNCTUATOR -> Set.of("", ")", ";", "{", "}", "=>").contains(previous.text());
      case STRING, VALUE -> false;
    };
  }

  /// Whether a `{` after the tokens read so far opens a class body: `class` precedes it in the same
  /// statement, with only a name and a superclass in between.
  private boolean startsClass() {
    var depth = 0;
    for (var at = tokens.size() - 1; at >= 0; at--) {
      var token = token(at);
      if (token.is(")")) {
        depth++;
      } else if (token.is("(") && depth-- == 0) {
        return false;
      } else if (depth == 0) {
        if (token.is(";") || token.is("{") || token.is("}")) {
          return false;
        }
        if (token.is("class")
            && !token(at - 1).is(".")
            && (at == tokens.size() - 1 || token(at + 1).type() == Type.WORD)) {
          return true;
        }
      }
    }
    return false;
  }

  /// Reads template text up to its end, or to a substitution whose tokens follow. A template
  /// without substitutions is a string.
  private void template(int start, boolean substituted) {
    while (position < source.length()) {
      var current = source.charAt(position);
      if (current == '\\') {
        position += 2;
      } else if (current == '`') {
        position++;
        if (substituted) {
          add(Type.VALUE, "", start);
        } else {
          add(Type.STRING, source.substring(start + 1, position - 1), start);
        }
        return;
      } else if (source.startsWith("${", position)) {
        open.push(new Open('$', start, true, false));
        tokens.add(new Token(Type.PUNCTUATOR, "${", position, position + 2, false));
        position += 2;
        return;
      } else {
        position++;
      }
    }
  }

  private void regularExpression() {
    var inClass = false;
    for (position++; position < source.length(); position++) {
      switch (source.charAt(position)) {
        case '\\' -> position++;
        case '[' -> inClass = true;
        case ']' -> inClass = false;
        case '/' -> {
          if (!inClass) {
            position++;
            while (position < source.length() && word(source.charAt(position))) {
              position++;
            }
            return;
          }
        }
        case '\n', '\r', '\u2028', '\u2029' -> {
          return;
        }
        default -> {}
      }
    }
  }

  private void skipUntil(char quote) {
    for (position++; position < source.length(); position++) {
      var current = source.charAt(position);
      if (current == '\\') {
        position++;
      } else if (current == quote) {
        position++;
        return;
      }
    }
    position = source.length();
  }

  private static boolean lineBreak(char value) {
    return value == '\n' || value == '\r' || value == '\u2028' || value == '\u2029';
  }

  private void add(Type type, String text, int start) {
    position = Math.min(position, source.length());
    var opened = open.peek();
    if (type == Type.WORD && opened != null && opened.members()) {
      members.add(tokens.size());
    }
    var operand =
        type != Type.WORD || !BEFORE_EXPRESSION.contains(text) || token(tokens.size() - 1).is(".");
    tokens.add(new Token(type, text, start, position, operand));
  }
}
