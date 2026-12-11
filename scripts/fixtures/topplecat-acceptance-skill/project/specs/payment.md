# Payment Spec

The payment confirmation remains part of the selected checkout delivery.

## Keep payment confirmation consistent

Given payment has been authorized
When confirmation is issued
Then the confirmation retains the payment identity

Given payment has not been authorized
When confirmation is issued
Then the confirmation omits the payment identity

Approved ID: `AC-CHECKOUT-003`.
