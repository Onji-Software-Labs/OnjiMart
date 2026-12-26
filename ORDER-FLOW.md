# Retailer and supplier order flow

## Core path
1. Supplier links a catalogue item to its store with a price and available stock.
2. Retailer selects their shop and adds the supplier's product to its cart.
3. Retailer selects a delivery date and time slot and submits the cart.
4. The order appears as New for the supplier and Active for the retailer.
5. The supplier can enter quantities or prices before confirming. Confirmation checks stock, deducts it once, and moves the order to Processing. Unavailable lines have a zero total. The supplier can mark a Processing order Delivered once delivery actually happens.
6. Both parties see Completed; unrelated accounts cannot read or update the order.

The existing local preview is intentionally not connected to a production database or to the live OTP or Google sign-in services. The local fixture test creates temporary accounts and catalogue records through the application's real MySQL-backed services and rolls them back. It does not test the external login providers.

## Verification
- Frontend: run the TypeScript compiler from ONJI and export the Expo web build.
- Backend: run OrderFlowTest for unit regressions. LocalOrderIntegrationTest runs only when ONJI_TEST_DB_PASSWORD is supplied; it targets the local preview database at 127.0.0.1:3307 using onji_local and validates the schema before exercising the full service path.

## Still required before release
- Confirm the normal login/onboarding paths with approved retailer and supplier test accounts and a sandbox OTP provider. Review account and catalogue access across the rest of the application; endpoint-level order ownership is not a full security review.
- Review and rotate embedded integration credentials before deployment; move them into environment-backed secrets and stop returning authentication codes in API responses.
- Check vendor connection approval, invoice and credit reconciliation, cancellation, rescheduling, separate orders placed by a supplier on behalf of a retailer, and on-device flows after agreeing their business rules. Those are not covered by the core order regression.
- Choose a production time zone and per-supplier delivery availability policy; the current slots are requests, not confirmed supplier availability.
