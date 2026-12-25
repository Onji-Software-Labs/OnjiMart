import { test } from "node:test";
import assert from "node:assert/strict";
import { invoiceAmounts, invoiceDocument } from "../lib/invoiceDocument.ts";

const invoice = {
  id: "sample-invoice",
  invoiceDate: "2026-12-25T10:00:00",
  supplierBusinessName: "Test & Supplier",
  retailerBusinessName: "Test Retailer",
  totalPrice: 150,
  deliveryCharge: 30,
  invoiceOrderItems: [{ productName: "Test <Apples>", quantity: 6, unitPrice: 20, totalPrice: 120 }],
};

test("partial-order invoice includes delivery once on screens and printed document", () => {
  assert.deepEqual(invoiceAmounts(invoice), { subtotal: 120, deliveryCharge: 30, grandTotal: 150 });
  const doc = invoiceDocument(invoice);
  assert.match(doc, /Subtotal: INR 120\.00/);
  assert.match(doc, /Delivery: INR 30\.00/);
  assert.match(doc, /Grand total: INR 150\.00/);
  assert.match(doc, /Test &lt;Apples&gt;<\/td><td>6<\/td><td>INR 20\.00<\/td><td>INR 120\.00/);
  assert.match(doc, /Test &amp; Supplier/);
  assert.doesNotMatch(doc, /<Apples>|INR 180\.00/);
});

test("missing fee and decimal totals retain the persisted amount", () => {
  assert.deepEqual(invoiceAmounts({ ...invoice, totalPrice: 0.3, deliveryCharge: 0.2 }),
    { subtotal: 0.1, deliveryCharge: 0.2, grandTotal: 0.3 });
  assert.deepEqual(invoiceAmounts({ ...invoice, deliveryCharge: null }),
    { subtotal: 150, deliveryCharge: 0, grandTotal: 150 });
});
