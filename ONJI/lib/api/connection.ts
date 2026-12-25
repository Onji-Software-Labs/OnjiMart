import axiosInstance from './axiosConfig';
import { secureStorage } from '@/lib/secureStorage';

export type ConnectionStatus = 'UNKNOWN' | 'NONE' | 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'RECEIVED_PENDING'| 'CANCELLED';

export const getConnectionStatus = async (supplierId: string): Promise<ConnectionStatus> => {
  const retailerId = await secureStorage.getItem('userId');
  if (!retailerId) throw new Error('Sign in to check connections.');
  const { data } = await axiosInstance.get('/api/connections/status', {params:{retailerId,supplierId}});
  if (!data || data.status === 'NONE' || data.status === 'CANCELLED') return 'NONE';
  if (data.status === 'PENDING') return data.initiatedBy === 'SUPPLIER' ? 'RECEIVED_PENDING' : 'PENDING';
  if (data.status === 'ACCEPTED') return 'ACCEPTED';
  throw new Error('Unknown connection status.');

};

export const sendConnectionRequest = async (supplierId: string): Promise<void> => {
  const retailerId = await secureStorage.getItem('userId');
  await axiosInstance.post('/api/connections/connect', null, {
    params: { retailerId, supplierId, initiatedBy: 'RETAILER' },
  });
};

export const cancelConnectionRequest = async (supplierId: string): Promise<void> => {
  const retailerId = await secureStorage.getItem('userId');
  await axiosInstance.delete('/api/connections/cancel', {
    params: { retailerId, supplierId },
  });
};