import type { InvoiceDetailsResponse } from "./api/invoice";

export function invoiceAmounts(invoice: InvoiceDetailsResponse) {
  const deliveryCharge = invoice.deliveryCharge ?? 0;
  const grandTotal = invoice.totalPrice;
  const subtotal = (Math.round(grandTotal * 100) - Math.round(deliveryCharge * 100)) / 100;
  return { subtotal, deliveryCharge, grandTotal };
}

const escapeHtml = (value: string) =>
  value.replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;",
  })[char] ?? char);

const money = (value: number) => "INR " + value.toFixed(2);

export function invoiceDocument(invoice: InvoiceDetailsResponse, retailerName?: string) {
  const { subtotal, deliveryCharge, grandTotal } = invoiceAmounts(invoice);
  const rows = (invoice.invoiceOrderItems ?? []).map((item) =>
    "<tr><td>" + escapeHtml(item.productName ?? "Item") + "</td><td>" + Number(item.quantity) +
    "</td><td>" + money(item.unitPrice) + "</td><td>" + money(item.totalPrice) + "</td></tr>"
  ).join("");
  return `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>OnjiMart invoice</title>
<style>
body{font:14px system-ui,sans-serif;color:#172419;margin:36px} h1{margin:0}
table{border-collapse:collapse;width:100%;margin:24px 0} td,th{padding:9px;border-bottom:1px solid #ddd;text-align:right}
td:first-child,th:first-child{text-align:left} thead{display:table-header-group} tr{break-inside:avoid}
.summary{text-align:right;break-inside:avoid} @page{margin:12mm}
</style></head><body><h1>OnjiMart Invoice</h1>
<p>Invoice reference: ${escapeHtml(invoice.id)}<br>Date: ${escapeHtml(invoice.invoiceDate.slice(0, 10))}</p>
<p>Supplier: ${escapeHtml(invoice.supplierBusinessName || "Supplier")}<br>
Retailer: ${escapeHtml(retailerName || invoice.retailerBusinessName || "Retailer")}</p>
<table><thead><tr><th>Product</th><th>Fulfilled</th><th>Unit price</th><th>Line total</th></tr></thead>
<tbody>${rows}</tbody></table><div class="summary"><p>Subtotal: ${money(subtotal)}</p>
<p>Delivery: ${money(deliveryCharge)}</p><p><strong>Grand total: ${money(grandTotal)}</strong></p></div>
</body></html>`;
}
