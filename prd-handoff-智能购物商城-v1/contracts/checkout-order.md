# Checkout and Order Contract

## Endpoints

- `GET /api/cart`
- `POST /api/cart/items`
- `POST /api/checkout/preview`
- `POST /api/orders` with `Idempotency-Key`
- `POST /api/orders/{orderId}/pay-simulated`
- `GET /api/orders` and `GET /api/orders/{orderId}`

## Rules

- Server re-reads SKU price/status and inventory; client amount and userId are ignored.
- Preview token expires in 10 minutes and is invalidated after successful order.
- Order creation, inventory reservation, item snapshots, address snapshot and status log are one transaction.
- Duplicate idempotency key returns the original result; concurrent stock conflict returns a typed business error.
- Only the authenticated owner can read or mutate their order; fulfillment roles access only permitted operational fields.
