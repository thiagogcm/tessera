package dev.nthings.site.examples;

import java.lang.module.ModuleFinder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import org.jspecify.annotations.Nullable;

/// Reads an example that is a part of a `module-info.java`, such as `requires org.example;`. The
/// project is compiled without its modules, so this looks the names up in their files.
///
/// @param files the address of the files of `codebase`
record Directives(Codebase codebase, String files) {
  private static final String OPEN = "module example {";

  /// The modules of the project that `example` requires, or `null` when it holds anything but
  /// directives. A module that neither the project nor Java has goes to `errors`, with its line in
  /// the documentation.
  @Nullable List<Mark> marks(Example example, BiConsumer<Integer, String> errors) {
    var info = ModuleInfo.parse(OPEN + example.code() + "\n}");
    if (info == null) {
      return null;
    }
    var marks = new ArrayList<Mark>();
    for (var required : info.requires()) {
      var name = required.toString();
      var start = info.start(required) - OPEN.length();
      var module = codebase.module(name);
      if (module != null) {
        marks.add(new Mark(start, start + name.length(), card(module)));
      } else if (ModuleFinder.ofSystem().find(name).isEmpty()) {
        var before = example.code().substring(0, start).chars().filter(c -> c == '\n').count();
        errors.accept(example.line() + (int) before, "module not found: " + name);
      }
    }
    return List.copyOf(marks);
  }

  private Card card(Codebase.Declared module) {
    var line = module.info().line();
    return new Card(
        "module",
        "",
        "module " + module.info().name(),
        module.info().about(),
        null,
        new Card.Reference(
            files + module.file().path + "#L" + line, "module-info.java, line " + line));
  }
}
