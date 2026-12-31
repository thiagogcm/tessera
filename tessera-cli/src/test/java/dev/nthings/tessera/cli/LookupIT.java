package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.object;
import static dev.nthings.tessera.cli.JsonReply.strings;
import static dev.nthings.tessera.cli.JsonReply.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Lookup and examples")
class LookupIT extends CommandLineSuite {
  @ParameterizedTest
  @CsvSource({
    "live dashboard, monitor",
    "wrong part owner, tabs",
    "tab navigation, tabs",
    "@media, preferences",
    "TimeHeatmap.pick, monitor",
    "components.Image.of, crop"
  })
  @DisplayName("a query leads to the example that shows it")
  void findsAnExample(String query, String name) throws Exception {
    assertThat(text(example(query), "name")).isEqualTo(name);
  }

  @ParameterizedTest
  @CsvSource({"TimeSeries.align, .align(", "TimeControls.panBuckets, .panBuckets("})
  @DisplayName("a member leads to code that calls it")
  void findsCallers(String member, String call) throws Exception {
    assertThat(text(example(member), "java")).contains(call);
  }

  @Test
  @DisplayName("lookup works in a project that does not compile")
  void worksInABrokenProject() throws Exception {
    Files.writeString(directory.resolve("pom.xml"), "broken project");
    Files.writeString(directory.resolve("Broken.java"), "class Broken {");
    var fix = run(0, "diagnose", "[image-dimensions] page \"Gallery\" > <img>");
    assertThat(text(fix, "data.rule.fix")).contains(".dimensions(width, height)");

    var checked = follow(list(run(0, "api", "linked range"), "next.1"));
    assertThat(text(checked, "data.examples.0")).isEqualTo("monitor");
    assertThat(directory.resolve("target")).doesNotExist();
  }

  @Test
  @DisplayName("an ambiguous name offers each owner, and a pattern lists inherited members")
  void followsAnAmbiguity() throws Exception {
    var choices = list(run(3, "api", "Item"), "error.next");
    var dropdown =
        choices.asList().stream()
            .map(JsonElement::getAsJsonArray)
            .filter(a -> a.get(a.size() - 1).getAsString().endsWith(".Dropdown.Item"))
            .findFirst()
            .orElseThrow();
    var info = follow(dropdown);
    assertThat(text(info, "data.owner")).endsWith(".Dropdown.Item");
    var signatures = list(run(0, "api", "Button.st*"), "data.items");
    assertThat(signatures.asList())
        .extracting(JsonElement::getAsString)
        .anyMatch(line -> line.contains("Button styles("));
    var owners = list(run(0, "api", "*.scopeStyles"), "data.items");
    assertThat(owners.asList())
        .extracting(JsonElement::getAsString)
        .anyMatch(line -> line.endsWith("ContentTabs.scopeStyles"));
  }

  @Test
  @DisplayName("a long list continues without repeating its first page")
  void continuesALongList() throws Exception {
    var first = run(0, "api", "Button.*");
    var next = follow(list(first, "next.0"));
    var earlier = list(first, "data.items").asList();
    var later = list(next, "data.items").asList();
    assertThat(later).isNotEmpty().doesNotContainAnyElementsOf(earlier);
  }

  @Test
  @DisplayName(
      "a query that names a file is not read from it, and a usage error leads back to an example")
  void treatsFilesAsData() throws Exception {
    // A file that also names an existing task must neither expand nor match that task.
    Files.writeString(directory.resolve("counter"), "Button.styles");
    var missing = object(run(3, "api", "@counter"), "error");
    assertThat(text(missing, "message")).contains("@counter");
    var error = object(run(2, "api", "Button", "--offset", "0", "--offset", "1"), "error");
    var schema = object(follow(list(error, "next.0")), "data");
    var query = list(schema, "examples.0");
    assertThat(text(follow(query), "data.name")).isEqualTo("monitor");
  }

  @Test
  @DisplayName("a type leads to the arguments that construct it")
  void showsConstructorArguments() throws Exception {
    assertThat(text(run(0, "api", "SeriesPlot"), "data.items.0"))
        .contains("SeriesPlot(", "int width", "int height");
  }

  @Test
  @DisplayName("an image token is not mistaken for the image component")
  void separatesTokensFromComponents() throws Exception {
    assertThat(list(run(0, "api", "DesignToken.Image"), "next").asList())
        .noneMatch(command -> strings(command.getAsJsonArray()).contains("crop"));
  }

  @Test
  @DisplayName("an inspection suggested outside a project explains what is missing")
  void suggestsAnInspection() throws Exception {
    var command = strings(list(run(0, "api", "inspect keyboard focus"), "next.0"));
    assertThat(command).containsSequence("--press", "Tab");
    assertThat(text(invoke(3, command), "error.code")).isEqualTo("project.missing");
  }

  @ParameterizedTest
  @MethodSource("conflicts")
  @DisplayName("the correction of a rejected command is a valid command")
  void correctsConflictingOptions(List<String> command) throws Exception {
    var correction = strings(list(run(2, command.toArray(String[]::new)), "error.next.0"));
    assertThat(text(invoke(3, correction), "error.code")).isEqualTo("project.missing");
  }

  static Stream<List<String>> conflicts() {
    return Stream.of(
        List.of("serve", "--project", "test site", "--reuse", "--watch", "src"),
        List.of(
            "inspect",
            "/forms/",
            "--selector",
            "main",
            "--layout",
            "--property",
            "--control-font-size"));
  }

  @Test
  @DisplayName("a retry keeps the pinned snapshot instead of running the project")
  void keepsThePinnedSnapshot() throws Exception {
    var id = "release-" + "0".repeat(64);
    var rejected = run(2, "inspect", "/", "--snapshot", id, "--reuse", "--accessibility");
    assertThat(strings(list(rejected, "error.next.0")))
        .containsSequence("--snapshot", id)
        .contains("--accessibility")
        .doesNotContain("--reuse");
  }

  @Test
  @DisplayName("the error, the schema and the completion of an option name its choices")
  void namesTheChoicesOfAnOption() throws Exception {
    var engine = run(2, "inspect", "/", "--accessibility", "--engine", "opera");
    assertThat(text(engine, "error.message")).contains("opera", "chromium", "firefox");
    var shell = run(2, "completion", "cmd");
    assertThat(text(shell, "error.message")).contains("cmd", "bash", "pwsh");
    assertThat(run(0, "schema").toString()).contains("\"choices\":[\"rest\",\"hover\",\"focus\"]");
    assertThat(execute(0, List.of("tessera", "completion", "bash"))).contains("chromium firefox");
  }

  @Test
  @DisplayName("the schema is printed without HTML escapes")
  void printsThePlainSchema() throws Exception {
    assertThat(execute(0, List.of("tessera", "schema")))
        .contains("the module's src/main")
        .doesNotContain("\\u0027", "\\u003c");
  }

  @Test
  @DisplayName("an example page is saved only where no file exists")
  void keepsAnExistingFile() throws Exception {
    var path = directory.resolve("local report.html");
    run(0, "examples", "check", "inspect", "--output", path.toString());
    assertThat(Files.readString(path)).contains("Java source", "Rendered HTML");
    Files.writeString(path, "keep my changes");
    run(4, "examples", "check", "inspect", "--output", path.toString());
    assertThat(Files.readString(path)).isEqualTo("keep my changes");
  }

  @Test
  @DisplayName("others can read a created example like any new directory")
  void createsAReadableExample() throws Exception {
    assumeTrue(Files.getFileStore(directory).supportsFileAttributeView("posix"));
    var project = directory.resolve("shared");
    run(0, "examples", "create", project.toString());
    var plain = Files.createDirectory(directory.resolve("plain"));
    assertThat(Files.getPosixFilePermissions(project))
        .isEqualTo(Files.getPosixFilePermissions(plain));
    try (var files = Files.list(directory)) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .noneMatch(name -> name.startsWith(".investigation"));
    }
  }

  @Test
  @DisplayName("creating an example again keeps the edited one")
  void keepsAnEditedExample() throws Exception {
    var project = directory.resolve("Checkout chart");
    run(0, "examples", "create", project.toString());
    var source = project.resolve("src/main/java/example/Checkout.java");
    var edit = Files.readString(source).replace("chart.line(", "chart.step(");
    Files.writeString(source, edit);
    var error = object(run(4, "examples", "create", project.toString()), "error");
    assertThat(text(error, "code")).isEqualTo("examples.exists");
    assertThat(Files.readString(source)).isEqualTo(edit);
    assertThat(project.resolve("target")).doesNotExist();
  }

  @Test
  @DisplayName("the guide is published offline, and never over another site")
  void publishesTheGuide() throws Exception {
    var output = directory.resolve("guide with spaces");
    run(0, "guide", "--output", output.toString());
    assertThat(Files.readString(output.resolve("index.html")))
        .contains("Read the installation guide");
    assertThat(Files.readString(output.resolve("guide/index.html"))).contains("Installation");
    assertThat(Files.readString(output.resolve("search-index.json"))).contains("Publishing");
    var other = Files.createDirectory(directory.resolve("my site"));
    Files.writeString(other.resolve("index.html"), "my homepage");
    run(4, "guide", "--output", other.toString());
    assertThat(Files.readString(other.resolve("index.html"))).isEqualTo("my homepage");
  }

  private JsonObject example(String query) throws Exception {
    var result = run(0, "api", query);
    return object(follow(list(result, "next.0")), "data");
  }
}
