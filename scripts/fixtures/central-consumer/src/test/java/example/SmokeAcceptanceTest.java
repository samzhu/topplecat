package example;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import org.junit.jupiter.api.DisplayName;

class SmokeAcceptanceTest {
  @ToppleAcceptanceTest("AC-CONSUMER-SMOKE")
  @DisplayName("Increment the selected value")
  void increments(ToppleCase c, ToppleScenario scenario, Counter counter) {
    scenario.given(counter).starts_at(c.input("value", Integer.class));
    scenario.when(counter).increments();
    scenario.then(counter).matches_expected(c);
  }

  static class Counter extends ToppleStage {
    private int value;

    @As("Start with the selected value")
    void starts_at(int value) {
      this.value = value;
    }

    @As("Increment the value")
    void increments() {
      value++;
    }

    @As("Match the expected value")
    void matches_expected(ToppleCase c) {
      c.verify("value", value);
    }
  }
}
