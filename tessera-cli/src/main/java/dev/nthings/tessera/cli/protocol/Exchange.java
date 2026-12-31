package dev.nthings.tessera.cli.protocol;

import com.google.gson.JsonElement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The files in one private directory through which the command process asks the worker a question
/// and reads its answer.
public record Exchange(Path folder) {
  public record Question(String site, Project project, Request request) {}

  private record Message(
      String site,
      String root,
      String target,
      boolean reusable,
      String type,
      JsonElement request) {}

  public void ask(Question question) throws IOException {
    var project = question.project();
    var request = question.request();
    var message =
        new Message(
            question.site(),
            project.root().toString(),
            project.target(),
            project.reusable(),
            request.getClass().getName(),
            Packaged.JSON.toJsonTree(request));
    Files.writeString(questionFile(), Packaged.JSON.toJson(message));
  }

  public Question question() throws IOException, ClassNotFoundException {
    var message = Packaged.JSON.fromJson(Files.readString(questionFile()), Message.class);
    var type = Class.forName(message.type()).asSubclass(Request.class);
    return new Question(
        message.site(),
        new Project(Path.of(message.root()), message.target(), message.reusable()),
        Packaged.JSON.fromJson(message.request(), type));
  }

  public void answer(Reply reply) throws IOException {
    Files.writeString(answerFile(), Packaged.JSON.toJson(reply));
  }

  /// The answer, or null when the worker ended without one.
  public @Nullable Reply answer() throws IOException {
    return Files.isRegularFile(answerFile())
        ? Packaged.JSON.fromJson(Files.readString(answerFile()), Reply.class)
        : null;
  }

  /// Where the Web Image compiler appends one decision per entry, in invocation order.
  public Path images() {
    return folder.resolve("images.log");
  }

  public List<Reply.Image> imageDecisions() throws IOException {
    return Files.isRegularFile(images())
        ? Files.readAllLines(images()).stream().map(Reply.Image::parse).toList()
        : List.of();
  }

  private Path questionFile() {
    return folder.resolve("question.json");
  }

  private Path answerFile() {
    return folder.resolve("answer.json");
  }
}
