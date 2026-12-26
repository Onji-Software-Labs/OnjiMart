export type OrderBucket = "active" | "delivered" | "cancelled";
export type OrderPeriod = "This week" | "Recent" | "This month";
export const orderPeriods: OrderPeriod[] = ["This week", "Recent", "This month"];

export function orderState(raw: unknown, completed?: boolean): { bucket: OrderBucket; label: string } {
  switch (typeof raw === "string" ? raw.trim().toUpperCase() : "") {
    case "NEW": return { bucket: "active", label: "Awaiting confirmation" };
    case "PROCESSING": return { bucket: "active", label: "Confirmed" };
    case "COMPLETED":
    case "DELIVERED": return { bucket: "delivered", label: "Delivered" };
    case "CANCELLED":
    case "CANCELED": return { bucket: "cancelled", label: "Cancelled" };
    default: return completed
      ? { bucket: "delivered", label: "Delivered" }
      : { bucket: "active", label: "Status unavailable" };
  }
}

type OrderEntry = { status: OrderBucket; supplierName: string; id: string; orderTime: number };

export function findOrders<T extends OrderEntry>(
  orders: readonly T[], bucket: OrderBucket, query: string, period: OrderPeriod | null, now = new Date(),
): T[] {
  const keyword = query.trim().toLowerCase().replace(/^#/, "");
  let start: number | null = null;
  if (period) {
    const from = new Date(now.getTime());
    from.setHours(0, 0, 0, 0);
    if (period === "This month") from.setDate(1);
    if (period === "This week") from.setDate(from.getDate() - ((from.getDay() + 6) % 7));
    if (period === "Recent") from.setDate(from.getDate() - 6);
    start = from.getTime();
  }
  return orders.filter(order =>
    order.status === bucket &&
    (!keyword || order.id.toLowerCase().includes(keyword) || order.supplierName.toLowerCase().includes(keyword)) &&
    (start === null || (order.orderTime >= start && order.orderTime <= now.getTime())),
  );
}

export function orderItemsTotal(
  order: { subtotal?: number | null; items?: readonly { totalPrice?: number | null }[] },
): number {
  // Do not adopt a legacy grandTotal (it may include an unconfigured tax estimate).
  if (typeof order.subtotal === "number" && Number.isFinite(order.subtotal)) return order.subtotal;
  return (order.items ?? []).reduce((sum, item) => sum +
    (typeof item.totalPrice === "number" && Number.isFinite(item.totalPrice) ? item.totalPrice : 0), 0);
}

const inr = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" });
export const formatOrderItemsTotal = (amount: number) => inr.format(amount);


/** Blank means no delivery charge; null means invalid input. */
export function parseDeliveryCharge(draft: string): number | undefined | null {
  const value = draft.trim();
  if (!value) return undefined;
  if (!/^(?:\d+(?:\.\d{1,2})?|\.\d{1,2})$/.test(value)) return null;
  const amount = Number(value);
  return Number.isFinite(amount) && amount <= Number.MAX_SAFE_INTEGER / 100 ? amount : null;
}

export const supplierOrderFilters = ["A–Z", "Most items", "Recent", "This month"] as const;
export type SupplierOrderFilter = typeof supplierOrderFilters[number];

export function filterSupplierOrders<T extends {
  id: string; supplierName: string; orderTime: number; productLines: number;
}>(orders: readonly T[], query: string, filter: SupplierOrderFilter | null, now = new Date()): T[] {
  const period = filter === "Recent" || filter === "This month" ? filter : null;
  const searchRows = orders.map(order => ({
    order, status: "active" as const, id: order.id,
    orderTime: order.orderTime, supplierName: order.supplierName,
  }));
  return findOrders(searchRows, "active", query, period, now)
    .map(row => row.order)
    .sort((a, b) => {
      if (filter === "A–Z") {
        const nameOrder = a.supplierName.localeCompare(b.supplierName, "en", { sensitivity: "base" });
        if (nameOrder) return nameOrder;
      }
      if (filter === "Most items" && a.productLines !== b.productLines) return b.productLines - a.productLines;
      return (b.orderTime || 0) - (a.orderTime || 0) || a.id.localeCompare(b.id);
    });
}
