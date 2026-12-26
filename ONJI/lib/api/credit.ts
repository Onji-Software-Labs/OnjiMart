import api from "./axiosConfig";

export type CreditStatus = "NEW" | "ONGOING" | "DECLINED";
export type CreditRequest = { id:string; retailerId:string; retailerName?:string; supplierId:string; status:CreditStatus; createdAt:string };

export async function listCreditRequests(supplierId: string, status: CreditStatus) {
  return (await api.get<CreditRequest[]>('/api/credit/' + encodeURIComponent(supplierId) + '/' + status)).data;
}
export async function getCreditRequest(supplierId: string, id: string) {
  return (await api.get<CreditRequest>('/api/credit/supplier/' + encodeURIComponent(supplierId) + '/request/' + encodeURIComponent(id))).data;
}
export async function decideCredit(supplierId: string, id: string, decision: 'accept' | 'decline') {
  return (await api.post<CreditRequest>('/api/credit/' + encodeURIComponent(supplierId) + '/' + encodeURIComponent(id) + '/' + decision)).data;
}
export async function getRetailerCredit(retailerId: string, supplierId: string) {
  const res = await api.get<CreditRequest>('/api/credit/retailer/' + encodeURIComponent(retailerId) + '/supplier/' + encodeURIComponent(supplierId));
  return res.status === 204 ? null : res.data;
}
export async function submitCredit(supplierId: string) {
  return (await api.post<CreditRequest>('/api/credit/submit', {supplierId})).data;
}
