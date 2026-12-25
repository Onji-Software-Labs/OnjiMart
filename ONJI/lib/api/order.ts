import axiosInstance from './axiosConfig';
export const submitOrder = async (cartId: string, deliveryDate: string, deliveryTimeSlot: string) => {
  try {
    const res = await axiosInstance.post(`/api/orders/submit`, {
      cartId,
      deliveryDate,
      deliveryTimeSlot
    });
    return res.data;
  } catch (error: any) {
    console.error("Order error:", error.response?.data || error.message);
    throw error;
  }
};

export const editOrder = async (
  orderId: string,
  items: {
    itemId: string;
    fulfilledQuantity: number;
    unitPrice: number;
  }[]
) => {
  try {
    const res = await axiosInstance.put(
      `/api/orders/${orderId}/edit`,
      { items }
    );

    return res.data;
  } catch (error: any) {
    console.error("Edit Order error:", error.response?.data || error.message);
    throw error;
  }
};

export const fulfillOrder = async (orderId: string) => {
  try {
    const res = await axiosInstance.put(
      `/api/orders/${orderId}/fulfill`
    );

    return res.data;
  } catch (error: any) {
    console.error(
      "Fulfill Order error:",
      error.response?.data || error.message
    );
    throw error;
  }
};

export const getOrderDetails = async (orderId: string) => {
  try {
    const res = await axiosInstance.get(`/api/orders/${orderId}`);

    return res.data;
  } catch (error: any) {
    console.error(
      "Get Order Details error:",
      error.response?.data || error.message
    );
    throw error;
  }
};
export async function markOrderDelivered(orderId: string) {
  const response = await axiosInstance.put('/api/orders/' + encodeURIComponent(orderId) + '/deliver');
  return response.data;
}

export async function cancelOrder(orderId: string) {
  const response = await axiosInstance.put('/api/orders/' + encodeURIComponent(orderId) + '/cancel');
  return response.data;
}
