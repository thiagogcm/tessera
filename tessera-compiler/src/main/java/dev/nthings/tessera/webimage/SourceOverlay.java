package dev.nthings.tessera.webimage;

import static java.lang.constant.ConstantDescs.*;

import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import java.io.File;
import java.io.IOException;
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeModel;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.Interfaces;
import java.lang.classfile.MethodModel;
import java.lang.classfile.TypeKind;
import java.lang.classfile.instruction.ExceptionCatch;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.classfile.instruction.LineNumber;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.net.URISyntaxException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/// Writes a native-image argument file for the current class path. Supply the argument file path
/// followed by the application class directories. With -Dtessera.sources=true a fresh overlay jar
/// comes first. Neither the application classes nor their dependencies are modified.
public final class SourceOverlay {
  private static final ClassDesc CAPTURE = ClassDesc.of(WebImageCapture.class.getName());
  private static final ClassDesc LOCATION = ClassDesc.of(SourceLocation.class.getName());
  private static final ClassFile CLASSES = ClassFile.of();
  private final Map<CallSite, Integer> sites = new HashMap<>();

  private SourceOverlay() {}

  public static void main(String[] args) throws IOException, URISyntaxException {
    writeArguments(
        Path.of(args[0]).toAbsolutePath(),
        Objects.requireNonNull(System.getProperty("java.class.path")),
        Arrays.stream(args).skip(1).map(Path::of).toList());
  }

  /// Writes the argument file `file` for `classPath`, tracing the classes under `applications` when
  /// `-Dtessera.sources=true` is set.
  public static void writeArguments(Path file, String classPath, List<Path> applications)
      throws IOException, URISyntaxException {
    Files.createDirectories(Objects.requireNonNull(file.getParent()));
    var path = classPath;
    if (Boolean.getBoolean("tessera.sources")) {
      var overlay = file.resolveSibling(file.getFileName() + ".jar");
      new SourceOverlay().write(overlay, applications);
      path = overlay + File.pathSeparator + path;
    }
    Files.writeString(file, "-cp \"" + path.replace("\\", "\\\\").replace("\"", "\\\"") + "\"\n");
  }

  private void write(Path overlay, List<Path> applications) throws IOException, URISyntaxException {
    var core =
        Path.of(
            Objects.requireNonNull(
                    Objects.requireNonNull(
                            WebImageCapture.class.getProtectionDomain().getCodeSource())
                        .getLocation())
                .toURI());
    try (var out = new JarOutputStream(Files.newOutputStream(overlay))) {
      if (Files.isDirectory(core)) {
        transform(core, out, true);
      } else {
        try (var jar = FileSystems.newFileSystem(core)) {
          transform(jar.getPath("/"), out, true);
        }
      }
      for (var classes : applications) {
        transform(classes, out, false);
      }
    }
  }

  private void transform(Path root, JarOutputStream out, boolean library) throws IOException {
    try (var entries = Files.walk(root)) {
      for (var entry :
          entries.filter(path -> path.toString().endsWith(".class")).sorted().toList()) {
        var model = CLASSES.parse(Files.readAllBytes(entry));
        var name = model.thisClass().asInternalName();
        if (name.equals("module-info")) {
          continue;
        }
        var descriptor = model.thisClass().asSymbol();
        boolean renderer = library && SourceProvenance.renderer(descriptor.packageName());
        ClassTransform transform = ClassTransform.ACCEPT_ALL;
        if (descriptor.equals(CAPTURE)) {
          transform =
              ClassTransform.transformingMethods(
                  method -> method.methodName().equalsString("enabled"),
                  (builder, element) -> {
                    if (element instanceof CodeModel) {
                      builder.withCode(code -> code.iconst_1().ireturn());
                    } else {
                      builder.with(element);
                    }
                  });
        } else {
          boolean storage =
              name.equals("dev/nthings/tessera/css/Declarations")
                  || name.equals("dev/nthings/tessera/visualization/SeriesPlot");
          boolean trace = !library || renderer;
          if (!storage && !trace) {
            continue;
          }
          if (storage) {
            transform = storage(model);
          }
          var source = model.findAttribute(Attributes.sourceFile());
          if (trace && source.isPresent()) {
            var file = source.get().sourceFile().stringValue();
            transform =
                transform.andThen((builder, element) -> {
                  if (element instanceof MethodModel method && method.code().isPresent()) {
                    var calls = new Calls(model, method.methodName().stringValue(), file, renderer);
                    builder.transformMethod(
                        method, java.lang.classfile.MethodTransform.transformingCode(calls));
                  } else {
                    builder.with(element);
                  }
                });
          }
        }
        out.putNextEntry(new JarEntry(name + ".class"));
        out.write(CLASSES.transformClass(model, transform));
        out.closeEntry();
      }
    }
  }

  private static ClassTransform storage(ClassModel model) {
    var owner = model.thisClass().asSymbol();
    String slot = "tesseraMetadata";
    return ClassTransform.dropping(Interfaces.class::isInstance)
        .andThen(
            ClassTransform.endHandler(builder -> {
              var interfaces = new ArrayList<ClassDesc>();
              model.interfaces().forEach(type -> interfaces.add(type.asSymbol()));
              interfaces.add(ClassDesc.of(WebImageCapture.Local.class.getName()));
              builder.withInterfaceSymbols(interfaces);
              builder.withField(
                  slot,
                  CD_Object,
                  ClassFile.ACC_PRIVATE | ClassFile.ACC_SYNTHETIC | ClassFile.ACC_TRANSIENT);
              builder.withMethodBody(
                  slot,
                  MethodTypeDesc.of(CD_Object),
                  ClassFile.ACC_PUBLIC,
                  code -> code.aload(0).getfield(owner, slot, CD_Object).areturn());
              builder.withMethodBody(
                  slot,
                  MethodTypeDesc.of(CD_void, CD_Object),
                  ClassFile.ACC_PUBLIC,
                  code -> code.aload(0).aload(1).putfield(owner, slot, CD_Object).return_());
            }));
  }

  private final class Calls implements CodeTransform {
    private final String type;
    private final String member;
    private final String file;
    private final boolean renderer;
    private int line;
    private int parent;

    private final ClassModel owner;
    private final ArrayList<ExceptionCatch> handlers = new ArrayList<>();

    Calls(ClassModel owner, String member, String file, boolean renderer) {
      this.owner = owner;
      this.type = owner.thisClass().asInternalName().replace('/', '.');
      this.member = member;
      this.file = file;
      this.renderer = renderer;
    }

    @Override
    public void atStart(CodeBuilder code) {
      parent = code.allocateLocal(TypeKind.REFERENCE);
      code.invokestatic(CAPTURE, "current", MethodTypeDesc.of(LOCATION)).astore(parent);
    }

    @Override
    public void accept(CodeBuilder code, CodeElement element) {
      if (element instanceof LineNumber number) {
        line = number.line();
      }
      // Run our cleanup before any user catch, including finally and resource cleanup.
      if (element instanceof ExceptionCatch handler) {
        handlers.add(handler);
      } else if (line > 0
          && element instanceof InvokeInstruction invoke
          && !invoke.owner().asInternalName().startsWith("java/")
          && !initializesThis(invoke)) {
        int id = sites.computeIfAbsent(new CallSite(type, member, file, line), _ -> sites.size());
        code.aload(parent)
            .loadConstant(id)
            .ldc(type)
            .ldc(member)
            .ldc(file)
            .loadConstant(line)
            .loadConstant(renderer ? 1 : 0)
            .invokestatic(
                CAPTURE,
                "enter",
                MethodTypeDesc.of(
                    CD_void,
                    LOCATION,
                    CD_int,
                    CD_String,
                    CD_String,
                    CD_String,
                    CD_int,
                    CD_boolean));
        // Restore on both edges of the invocation. Rethrow inside the original protected
        // region so the application sees the same exception with the original catch order.
        var start = code.newBoundLabel();
        code.with(element);
        var end = code.newBoundLabel();
        var resume = code.newLabel();
        code.goto_(resume);
        var failed = code.newBoundLabel();
        code.exceptionCatchAll(start, end, failed);
        restore(code);
        code.athrow();
        code.labelBinding(resume);
        restore(code);
      } else {
        code.with(element);
      }
    }

    // The verifier forbids a handler spanning the transition from uninitialized this.
    // Constructor delegation inherits the caller's site.
    private boolean initializesThis(InvokeInstruction call) {
      return member.equals("<init>")
          && call.name().equalsString("<init>")
          && (call.owner().equals(owner.thisClass())
              || owner.superclass().filter(call.owner()::equals).isPresent());
    }

    @Override
    public void atEnd(CodeBuilder code) {
      handlers.forEach(code::with);
    }

    private void restore(CodeBuilder code) {
      code.aload(parent).invokestatic(CAPTURE, "restore", MethodTypeDesc.of(CD_void, LOCATION));
    }
  }
}
