package example;

import module dev.nthings.tessera.browser;

import static dev.nthings.tessera.core.Elements.*;

// On the publishing side, contribute Workers.SUM to the page containing this Web Image.
public class WorkerClient {
  private String status = "Computing…";
  private boolean pending = true;

  public BrowserRoot mount(String hostId) {
    return BrowserRoot.mount(hostId, context -> view());
  }

  private TagElement view() {
    var panel = section(p(status).role(Role.STATUS));
    if (pending) {
      panel.child(Live.effect("total", this::start));
    }
    return panel;
  }

  private void start(BrowserServices owner) {
    var worker =
        owner.worker(
            "sum",
            event -> {
              status =
                  switch (event) {
                    case WorkerEvent.Text(String value) -> "Total " + value;
                    case WorkerEvent.Failure(var stage, String reason) -> stage + " " + reason;
                    case WorkerEvent.Bytes ignored -> "Expected a text result";
                  };
              // This callback requests a render. Removing the effect terminates the worker.
              pending = false;
            });
    worker.send(new byte[] {2, 3});
  }

  public static void main(String[] args) {
    // The JVM builds the view. The browser starts its effect after the first commit.
    new WorkerClient().view().intoElement();
  }
}
