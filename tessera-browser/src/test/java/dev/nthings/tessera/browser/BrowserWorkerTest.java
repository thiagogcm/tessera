package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Messages sent while a dedicated worker starts")
class BrowserWorkerTest {
  @Test
  @DisplayName("queued text and copied bytes arrive in order before the next send")
  void starts() {
    var worker = new BrowserWorker();
    worker.bind(worker::dispose);
    var input = new byte[] {0, 127, -128, -1};
    worker.send("測定");
    worker.send(input);
    input[0] = 42;
    var messages = new ArrayList<Object>();
    worker.ready((value, binary) ->
        messages.add(binary ? value.getBytes(StandardCharsets.ISO_8859_1) : value));
    worker.send("end");
    assertThat(messages).containsExactly("測定", new byte[] {0, 127, -128, -1}, "end");
    worker.cancel();
    worker.cancel();
    assertThatIllegalStateException().isThrownBy(() -> worker.send("again"));
  }

  @Test
  @DisplayName("a rejected send leaves accepted work intact and the open worker can still send")
  void backpressure() {
    var worker = new BrowserWorker();
    worker.bind(worker::dispose);
    var accepted = new ArrayList<String>();
    worker.send("first");
    accepted.add("first");
    assertThatIllegalStateException().isThrownBy(() -> worker.send(new byte[8 * 1024 * 1024]));
    assertThatIllegalStateException()
        .isThrownBy(() -> {
          for (var i = 0; i < 1000; i++) {
            var message = "item " + i;
            worker.send(message);
            accepted.add(message);
          }
        });
    var sent = new ArrayList<String>();
    worker.ready((value, _) -> sent.add(value));
    assertThat(sent).containsExactlyElementsOf(accepted);
    worker.send("done");
    assertThat(sent).endsWith("done");
  }
}
