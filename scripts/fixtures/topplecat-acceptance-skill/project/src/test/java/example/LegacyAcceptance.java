package example;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import org.junit.jupiter.api.DisplayName;

final class LegacyAcceptance {
  @ToppleAcceptanceTest("AC-OLD")
  @DisplayName("Keep the earlier contract available to whole-contract maintenance")
  void oldContract(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
    scenario.given(checkout).old_contract_has_state(c.input("legacy", Legacy.class));
    scenario.when(checkout).checks_the_earlier_contract();
    scenario.then(checkout).earlier_contract_remains_available(c);
  }

  record Legacy(boolean available) {}

  static class CheckoutStage extends ToppleStage {
    private Legacy legacy;
    private boolean oldContractAvailable;

    @As("the earlier contract has a recorded state")
    void old_contract_has_state(Legacy legacy) {
      this.legacy = legacy;
    }

    @As("the earlier contract is checked")
    void checks_the_earlier_contract() {
      oldContractAvailable = legacy.available();
    }

    @As("the earlier contract remains available")
    void earlier_contract_remains_available(ToppleCase c) {
      c.verify("oldContractAvailable", oldContractAvailable);
    }
  }
}
