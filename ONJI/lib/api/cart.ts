import axiosInstance from './axiosConfig';

export interface ICartItemDTO {
  id: string;
  productId: string;
  productName: string;
  price: number;
  quantity: number;
  totalPrice: number;
}

export interface ICartDTO {
  id: string;
  shopId: string;
  shopName?: string | null;
  shopAddress?: string | null;
  items: ICartItemDTO[];
}

export const getCartByShopId = async (shopId: string): Promise<ICartDTO[]> => {
  const response = await axiosInstance.get<ICartDTO[]>(`/api/carts/${shopId}`);
  return response.data;
};



export const getCartItemsBySupplier = async (
  shopId: string,
  supplierId: string
): Promise<ICartItemDTO[]> => {
  const response = await axiosInstance.get<ICartItemDTO[]>(
    `/api/carts/${shopId}/${supplierId}/items`
  );
  return response.data;
};