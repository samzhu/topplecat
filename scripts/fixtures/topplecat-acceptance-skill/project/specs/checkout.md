# Checkout Spec

Discounts and receipts share a checkout delivery.

## Apply the checkout discount

Given a cart qualifies for checkout
And the cart has an active discount
When the customer submits the cart
Then the checkout total includes the discount

Given a cart does not qualify
But the cart has no eligible promotion
When the customer submits the cart
Then the checkout total remains unchanged

Approved ID: `AC-CHECKOUT-001`.

### Keep the receipt complete

Given a completed checkout
When the receipt is generated
Then the receipt contains the order identity

Approved ID: `AC-CHECKOUT-002`.
