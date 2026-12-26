# OnjiMart release readiness

The core workflow is supplier listing, retailer checkout, stock confirmation, delivery and invoice. Retailers can cancel before confirmation; no stock is consumed on cancellation. Retailers can send a supplier credit request, and suppliers can approve or decline it. Credit approval does not disburse credit or collect a payment.

## Configuration and rollout

- Provide separate staging and production databases. Configure MySQL, Wati and Google integration values through environment-managed secrets, not source code. Rotate the credentials previously committed in Git and invalidate old signed sessions before exposing the updated authentication flow.
- Set ONJI_AUTH_SIGNING_KEY to a Base64-encoded key generated from at least 64 random bytes. Keep one consistent key per deployment. Set EXPO_PUBLIC_API_URL to an HTTPS API origin in staging and production.
- Configure WATI_API_URL, WATI_API_TOKEN and WATI_TEMPLATE_NAME with approved credentials and template values. Local challenge tests use a mocked Wati endpoint. The current challenge store is per backend process; keep OTP on one instance or adopt a shared challenge store before multi-instance staging or production.
- Verify OTP receipt and entry for test users for both retailer and supplier, role onboarding, session expiry, resends, and notification behavior on Android and iOS. Do not use real customer records for this test.
- Before launch, confirm invoice tax and legal fields, due dates/credit limits and payment reporting, and the policy for orders cancelled after confirmation. Those are not inferred from the demo. The app does not collect payments or perform settlements.
- Choose the deployment accounts, approved staging environment and release owner; verify database backups, rollback and monitoring before production. Historical invoices are not rewritten by the local changes.

## Automated checks

Run the frontend TypeScript check and Expo web export. Run the backend OtpChallengeTest and OrderFlowTest. To run LocalOrderIntegrationTest, set ONJI_TEST_DB_PASSWORD for the local MySQL preview account on 127.0.0.1:3307; test fixtures are rolled back. Use a separately generated non-production signing key in tests.

## Connection acceptance

- A new retailer-to-supplier request must persist across a refresh. Only the sender can cancel a pending request, only the recipient can accept it, and an accepted connection cannot be cancelled via the pending-request endpoint. A cancelled request can be sent again.
- Checkout requires an accepted connection. It does not require the retailer or supplier to change any WhatsApp or account configuration for local fixture testing.
- The local integration regression uses two synthetic businesses and exercises connect, refresh, cancel, resend, acceptance, order, fulfilment and invoice. This is independent of native device QA.
- Do not open a PR, merge to main, or dispatch a release workflow just to test changes under ONJI. Existing GitHub workflows can trigger EAS Android builds and email a build link on main. Use non-distributing local tests unless the release path is intentionally approved. Browser checks are not native-device proof.


## Invoice acceptance

- The persisted invoice total already includes delivery. For 10 requested at INR 20, six fulfilled and INR 30 delivery, both roles must see INR 120 subtotal, INR 30 delivery and INR 150 total. Local MySQL verifies issue, retry, detail and both role lists; invoicing does not deduct stock or collect payment.
- From either role's invoice details, Chrome can open the invoice print view and save it as PDF; local browser fixtures checked both screens and generated PDF files. On Android/iOS the action generates a file for the system share sheet; verify this on actual devices before release. The document is not a tax-compliance sign-off.
- Run the shared invoice document regression with Node 24: node --test ONJI/scripts/invoice-document.test.mjs


## Checkout acceptance

- Verify two shops under one retailer: checkout reads the cart for the shop it was opened from, not the last shop selected in app storage. Cart routes check shop ownership before returning addresses or applying edits.
- A quantity edit must be saved before order submission. A failed save leaves checkout open with a retry message; it does not submit the order. The resulting retailer and supplier order views display the order shop.
- Delivery dates and times are requests, not verified supplier availability. The address is read from the order's linked shop; a historical address snapshot and an in-checkout shop switch are not included.

## Order history and invoice checks

- Retailer order history separates active, delivered and cancelled orders. It reflects the actual order state, and supports supplier or order ID search and date filters.
- Both roles show the items total from order data. Order views do not apply an assumed GST rate. A supplier can issue an invoice after delivery with an optional delivery charge. The retailer gets one in-app notice and can open the same invoice from the delivered order. The app does not collect payments.
- Synthetic regression: seven units requested at ₹20, six fulfilled, then ₹30 delivery. Both roles see ₹120 in items and a ₹150 issued invoice. Reopening or retrying issuance must return the same invoice. Cancelling before confirmation must not change stock.
- The invoice-for-order API returns no invoice until issuance, and then returns the existing invoice only to the retailer or supplier on that order. The authenticated MySQL regression also checks credit submission, approval and rejected decision changes without money movement.
- Run both presentation tests: node --test ONJI/scripts/order-presentation.test.mjs ONJI/scripts/invoice-document.test.mjs.

## Mobile build handoff

- Build from the feature branch only for private testing. The app and staging API must both include the latest branch; the invoice lookup is new. Validate Android and iOS on devices before treating the branch as release-ready.
- Use only synthetic staging accounts and a separate database. Real delivery, money movement, GST configuration and WhatsApp are not part of these local tests.
