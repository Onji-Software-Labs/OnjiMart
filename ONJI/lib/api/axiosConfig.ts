import axios from 'axios';
import { secureStorage } from '@/lib/secureStorage';

const PUBLIC_ROUTES = ['/api/auth/send-otp', '/api/auth/login'];

const axiosInstance = axios.create({
  baseURL: process.env.EXPO_PUBLIC_API_URL || 'http://35.207.226.72:5000',
  timeout: 15000, // ⛔ important for detecting hangs
  headers: {
    'Content-Type': 'application/json',
    'ngrok-skip-browser-warning': 'true',
  },
});

// ===============================
// 🔥 REQUEST INTERCEPTOR
// ===============================
axiosInstance.interceptors.request.use(async config => {
  const isPublic = PUBLIC_ROUTES.some(route => config.url?.includes(route));
  if (!isPublic && !config.headers.Authorization) {
    const token = await secureStorage.getItem('token') || await secureStorage.getItem('jwtToken');
    if (token) config.headers.Authorization = 'Bearer ' + token;
  }
  return config;
});

export default axiosInstance;
