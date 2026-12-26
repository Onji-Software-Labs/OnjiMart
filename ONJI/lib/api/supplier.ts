// Supplier API client placeholder
// Retailer API client placeholder
import axiosInstance from '@/lib/api/axiosConfig';

export interface BusinessSupplier {
  retailerId: string;
  businessId?: string;
  name: string;
  address: string;
  city: string;
  pincode: number;
  contactNumber?: string;
  categoryIds: string[];
  subCategoryIds: string[];
  userId: string;
  fullName: string;
  businessName: string;
  rating: number;
  userType: string;
  profileImageUrl?: string;
}

type CreateSupplierBusiness = Pick<BusinessSupplier, 'name' | 'address' | 'city' | 'contactNumber' | 'categoryIds' | 'subCategoryIds'> & {
  supplierId: string;
  pincode: number | string;
  userType: string;
  profileImageUrl?: string;
};
export const createSupplierBusiness = async (payload: CreateSupplierBusiness) => {
  const response = await axiosInstance.post('/api/supplier-business/create-full', payload);
  return response.data;
};

// api.ts
export const getCategories = async () => {
  const response = await axiosInstance.get('/api/categories');
  return response.data; // parent categories
};

export const getSubCategories = async () => {
  const response = await axiosInstance.get('/api/subcategories'); // adjust endpoint
  return response.data; // shape you shared above
};

/**
 * Fetches all suppliers not yet associated with the current retailer.
 * JWT token is injected automatically by the axiosInstance interceptor.
 */
export const getAllSuppliers = async (): Promise<BusinessSupplier[]> => {
  const response = await axiosInstance.get<BusinessSupplier[]>('/api/supplier-business/all');
  return response.data;
};

export const getMySuppliers = async (retailerId: string) => {
  try {
    const response = await axiosInstance.get(`/retailers/${retailerId}/suppliers`);
    
    // Return the 'content' array because this specific endpoint returns paginated data!
    return response.data.content; 
  } catch (error: any) {
    console.error("Failed to fetch my suppliers:", error.response?.data || error.message);
    throw error;
  }
};

export const getUnconnectedSuppliers = async (retailerId: string) => {
  const response = await axiosInstance.get(
    `/retailers/${retailerId}/suppliers/unconnected`
  );

  return response.data.content;
};

export const getUnconnectedRetailers = async (supplierId: string) => {
  const response = await axiosInstance.get(`/suppliers/${supplierId}/retailers/unconnected`);
  return response.data?.content || [];
};