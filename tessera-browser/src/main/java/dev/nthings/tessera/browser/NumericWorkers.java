package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.NumericDom;
import dev.nthings.tessera.internal.mount.Lifetime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// A bounded group of dedicated workers, owned by the effect or root that started it. Each Web
/// Image runs a separate Java heap and preserves its state between batches.
public final class NumericWorkers implements Cancellable {
  /// One partition's work. The input is the same for all partitions. Write the result into output,
  /// whose underlying storage may be reused from the previous batch.
  public record Request(
      int index, int partitions, int steps, NumericFrame input, NumericFrame output) {}

  /// Install from a worker Web Image's main method. Run each request on one long-lived Java virtual
  /// thread, leaving the event stack free. An uncaught exception fails the group.
  public static void serve(Consumer<Request> compute) {
    var queue = new ArrayBlockingQueue<JSObject>(1);
    NumericDom.listen(queue::add);
    Thread.ofVirtual()
        .name("numeric-worker")
        .start(() -> {
          try {
            while (true) {
              var packet = queue.take();
              var input =
                  new NumericFrame(Objects.requireNonNull(Dom.object(packet, "fields")), null);
              var output = new NumericFrame(null, Dom.object(packet, "recycle"));
              try {
                compute.accept(
                    new Request(
                        (int) Dom.number(packet, "index"),
                        (int) Dom.number(packet, "partitions"),
                        (int) Dom.number(packet, "steps"),
                        input,
                        output));
                NumericDom.reply(packet, output.consume());
              } finally {
                input.release();
                output.release();
              }
            }
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            NumericDom.fail("Calculation interrupted");
          } catch (RuntimeException failure) {
            NumericDom.fail(failure.toString());
          }
        });
  }

  private final String name;
  private final int group = NumericDom.group();
  private final Consumer<WorkerEvent.Failure> failed;
  private final JSObject[] peers;
  private final @Nullable JSObject[] replies;
  private final List<JSObject> cleanups = new ArrayList<>();
  private int ready;
  private int remaining;
  private int batch;
  private int steps;
  private @Nullable JSObject pending;
  private @Nullable Consumer<List<NumericFrame>> receive;
  private Lifetime.@Nullable Task task;

  NumericWorkers(String name, int partitions, Consumer<WorkerEvent.Failure> failed) {
    if (partitions < 1) {
      throw new IllegalArgumentException("Expected at least one partition");
    }
    this.name = Objects.requireNonNull(name);
    this.failed = Objects.requireNonNull(failed);
    peers = new JSObject[partitions];
    replies = new @Nullable JSObject[partitions];
  }

  Runnable start(Lifetime.Task handle) {
    task = handle;
    for (int i = 0; i < peers.length; i++) {
      int index = i;
      cleanups.add(
          Dom.worker(
              name,
              peer ->
                  handle.run(() -> {
                    peers[index] = peer;
                    if (++ready == peers.length && pending != null) {
                      dispatch();
                    }
                  }),
              packet -> handle.run(() -> accept(index, packet)),
              (kind, message) ->
                  fail(
                      WorkerEvent.Stage.valueOf(BrowserServices.text(kind)),
                      BrowserServices.text(message))));
    }
    return () -> {
      task = null;
      pending = null;
      receive = null;
      Arrays.fill(peers, null);
      Arrays.fill(replies, null);
      cleanups.forEach(Dom::release);
      cleanups.clear();
    };
  }

  public int partitions() {
    return peers.length;
  }

  /// True when a submission is legal, including the first batch during worker startup. False inside
  /// the result callback, until the frames are returned for recycling.
  public boolean available() {
    return task != null && receive == null;
  }

  /// Consume input and ask every partition to advance by the given number of steps. Zero is useful
  /// for initialization or a single calculation. One batch may be outstanding, including during
  /// startup. The receiver borrows the frames in partition order only while it runs. To display
  /// changes, schedule a preview frame or invalidate the root.
  public void submit(int steps, NumericFrame input, Consumer<List<NumericFrame>> completed) {
    if (task == null) {
      throw new IllegalStateException("Worker group stopped");
    }
    if (!available()) {
      throw new IllegalStateException("A batch is already outstanding");
    }
    if (steps < 0) {
      throw new IllegalArgumentException("Expected non-negative steps");
    }
    Objects.requireNonNull(completed);
    pending = input.consume();
    this.steps = steps;
    receive = completed;
    batch = batch == Integer.MAX_VALUE ? 1 : batch + 1;
    if (ready == peers.length) {
      dispatch();
    }
  }

  private void dispatch() {
    var fields = Objects.requireNonNull(pending);
    pending = null;
    remaining = peers.length;
    for (int i = 0; i < peers.length; i++) {
      NumericDom.send(peers[i], group, batch, i, peers.length, steps, fields, replies[i]);
      replies[i] = null;
    }
  }

  private void accept(int i, JSObject packet) {
    var callback = receive;
    if (callback == null
        || pending != null
        || replies[i] != null
        || !NumericDom.matches(packet, group, batch, i, peers.length, steps)) {
      fail(WorkerEvent.Stage.DECODE, "Unexpected numerical reply from " + name + " partition " + i);
      return;
    }
    replies[i] = Objects.requireNonNull(Dom.object(packet, "fields"));
    if (--remaining != 0) {
      return;
    }
    var frames = new ArrayList<NumericFrame>(peers.length);
    for (var reply : replies) {
      frames.add(new NumericFrame(reply, null));
    }
    try {
      callback.accept(List.copyOf(frames));
    } finally {
      frames.forEach(NumericFrame::release);
      receive = null;
    }
  }

  private void fail(WorkerEvent.Stage stage, String message) {
    if (task != null) {
      task.update(() -> {
        cancel();
        failed.accept(new WorkerEvent.Failure(stage, message));
      });
    }
  }

  @Override
  public void cancel() {
    if (task != null) {
      task.cancel();
    }
  }
}
