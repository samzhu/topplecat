package example;

import io.github.samzhu.topplecat.junit.As;
import io.github.samzhu.topplecat.junit.ToppleAcceptanceTest;
import io.github.samzhu.topplecat.junit.ToppleCase;
import io.github.samzhu.topplecat.junit.ToppleScenario;
import io.github.samzhu.topplecat.junit.ToppleStage;
import org.junit.jupiter.api.DisplayName;

// Synthetic, read-only fixture material for the deterministic package/source/assertion contract.
// The test observes the authored contract; it never compiles or edits it.
/** Rules for checkout discounts, receipts, and payment confirmation. */
@DisplayName("Checkout")
final class CheckoutAcceptanceTest {
  /** A qualifying cart receives its active discount when submitted. */
  @ToppleAcceptanceTest("AC-CHECKOUT-001")
  @DisplayName("Apply the checkout discount when the cart qualifies")
  void checkoutAppliesDiscount(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
    scenario.given(checkout).cart_qualifies(c.input("cart", Cart.class));
    scenario.when(checkout).submits_the_cart();
    scenario.then(checkout).total_includes_the_discount(c);
  }

  /** Read the order identity from the completed receipt. */
  @ToppleAcceptanceTest("AC-CHECKOUT-002")
  @DisplayName("Keep the order identity in the completed receipt")
  void receiptKeepsIdentity(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
    scenario.given(checkout).completed_checkout(c.input("checkout", Checkout.class));
    scenario.when(checkout).generates_the_receipt();
    scenario.then(checkout).receipt_contains_the_order_identity(c);
  }

  /** Preserve the identity of an authorized payment. */
  @ToppleAcceptanceTest("AC-CHECKOUT-003")
  @DisplayName("Keep the payment identity in the confirmation")
  void paymentKeepsIdentity(ToppleCase c, ToppleScenario scenario, CheckoutStage checkout) {
    scenario.given(checkout).payment_has_an_authorization_state(c.input("payment", Payment.class));
    scenario.when(checkout).issues_the_confirmation();
    scenario.then(checkout).confirmation_retains_the_payment_identity(c);
  }

  record Cart(boolean qualifies) {}

  record Checkout(boolean completed) {}

  record Payment(boolean authorized) {}

  static class CheckoutStage extends ToppleStage {
    private Cart cart;
    private Checkout checkout;
    private Payment payment;
    private boolean discountApplied;
    private boolean orderIdentityPresent;
    private boolean paymentIdentityPresent;

    @As("the cart qualifies for checkout")
    void cart_qualifies(Cart cart) {
      this.cart = cart;
    }

    @As("the customer submits the cart")
    void submits_the_cart() {
      discountApplied = cart.qualifies();
    }

    @As("the checkout total includes the discount")
    void total_includes_the_discount(ToppleCase c) {
      c.verify("discountApplied", discountApplied);
    }

    @As("the completed checkout exists")
    void completed_checkout(Checkout checkout) {
      this.checkout = checkout;
    }

    @As("the receipt is generated")
    void generates_the_receipt() {
      orderIdentityPresent = checkout.completed();
    }

    @As("the receipt contains the order identity")
    void receipt_contains_the_order_identity(ToppleCase c) {
      c.verify("orderIdentityPresent", orderIdentityPresent);
    }

    @As("the payment authorization is recorded")
    void payment_has_an_authorization_state(Payment payment) {
      this.payment = payment;
    }

    @As("the confirmation is issued")
    void issues_the_confirmation() {
      paymentIdentityPresent = payment.authorized();
    }

    @As("the confirmation retains the payment identity")
    void confirmation_retains_the_payment_identity(ToppleCase c) {
      c.verify("paymentIdentityPresent", paymentIdentityPresent);
    }
  }
}
