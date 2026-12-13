package example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExistingTest {
  @Test
  void serviceStatusRemainsAvailable() {
    assertEquals("ready", new ExistingService().status());
  }
}
