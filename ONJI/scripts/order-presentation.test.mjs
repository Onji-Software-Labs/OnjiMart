import { test } from 'node:test';
import assert from 'node:assert/strict';
import { filterSupplierOrders, findOrders, formatOrderItemsTotal, orderItemsTotal, orderState, parseDeliveryCharge }
  from '../lib/orderPresentation.ts';

test('pending, confirmed, delivered and cancelled resolve to the right states', () => {
  assert.deepEqual(orderState('NEW'), { bucket: 'active', label: 'Awaiting confirmation' });
  assert.deepEqual(orderState('PROCESSING'), { bucket: 'active', label: 'Confirmed' });
  assert.deepEqual(orderState('COMPLETED'), { bucket: 'delivered', label: 'Delivered' });
  assert.deepEqual(orderState('CANCELLED', true), { bucket: 'cancelled', label: 'Cancelled' });
  assert.equal(orderState('NEW', true).label, 'Awaiting confirmation');
  assert.equal(orderState(undefined, true).bucket, 'delivered');
});

test('order history searches by supplier or short ID and respects group and date', () => {
  const time = (day) => new Date(2026, 11, day, 10).getTime();
  const rows = [
    { id: 'abc1230', supplierName: 'Green Grocer', status: 'active', orderTime: time(25) },
    { id: 'abc1240', supplierName: 'Green Grocer', status: 'cancelled', orderTime: time(24) },
    { id: 'abc1250', supplierName: 'Green Grocer', status: 'active', orderTime: time(12) },
    { id: 'xyz0000', supplierName: 'Another Supplier', status: 'delivered', orderTime: time(24) },
  ];
  const now = new Date(2026, 11, 26, 12);
  assert.deepEqual(findOrders(rows, 'active', 'green grocer', 'This week', now), rows.slice(0, 1));
  assert.deepEqual(findOrders(rows, 'cancelled', '#ABC124', 'Recent', now), rows.slice(1, 2));
  assert.deepEqual(findOrders(rows, 'active', '', 'This month', now), [rows[0], rows[2]]);
  assert.deepEqual(findOrders(rows, 'delivered', 'Green', null, now), []);
});

test('order amounts use item value rather than estimated legacy tax', () => {
  assert.equal(orderItemsTotal({ subtotal: 120, grandTotal: 126 }), 120);
  assert.equal(orderItemsTotal({ subtotal: 0, items: [{ totalPrice: 120 }] }), 0);
  assert.equal(orderItemsTotal({ items: [{ totalPrice: 20 }, { totalPrice: 100 }] }), 120);
  assert.equal(formatOrderItemsTotal(120), '₹120.00');
});

test('invoice delivery charges allow blank, zero and paise, but not malformed input', () => {
  assert.equal(parseDeliveryCharge('  '), undefined);
  assert.equal(parseDeliveryCharge('0'), 0);
  assert.equal(parseDeliveryCharge('30.25'), 30.25);
  assert.equal(parseDeliveryCharge('.5'), 0.5);
  for (const invalid of ['-1', '1e3', '12.345', 'Infinity', 'NaN', '1,50', '9007199254740992']) {
    assert.equal(parseDeliveryCharge(invalid), null, invalid);
  }
});


test('supplier orders search, sort and filter real rows without mixing status tabs', () => {
  const today = new Date(2026, 11, 26, 12);
  const rows = [
    { id: 'order-2', supplierName: 'Zulu Shop', productLines: 2, orderTime: new Date(2026, 11, 25).getTime() },
    { id: 'order-1', supplierName: 'Alpha Shop', productLines: 8, orderTime: new Date(2026, 11, 2).getTime() },
  ];
  assert.deepEqual(filterSupplierOrders(rows, "zulu", null, today), [rows[0]]);
  assert.deepEqual(filterSupplierOrders(rows, "#order-1", null, today), [rows[1]]);
  assert.deepEqual(filterSupplierOrders(rows, "", "A–Z", today), [rows[1], rows[0]]);
  assert.deepEqual(filterSupplierOrders(rows, "", "Most items", today), [rows[1], rows[0]]);
  assert.deepEqual(filterSupplierOrders(rows, "", "Recent", today), [rows[0]]);
  assert.deepEqual(filterSupplierOrders(rows, "", "This month", today), rows);
});
