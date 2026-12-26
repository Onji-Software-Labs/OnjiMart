import axios from 'axios';
import Constants from 'expo-constants';
import { secureStorage } from '@/lib/secureStorage';

const PUBLIC_ROUTES = ['/api/auth/send-otp', '/api/auth/login'];

const origin = typeof window === 'undefined' ? undefined : window.location.origin;
const localBrowser = typeof window !== 'undefined' && ['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname);
const apiBaseURL = localBrowser ? origin : process.env.EXPO_PUBLIC_API_URL || origin;

const axiosInstance = axios.create({
  baseURL: apiBaseURL,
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
  const extra = Constants.expoConfig?.extra;
  if (extra?.androidQa === true) {
    if (typeof extra.qaApiOrigin !== 'string' || !config.url?.startsWith('/api/')) {
      throw new Error('Android QA requests require the configured test backend.');
    }
    if (apiBaseURL && new URL(apiBaseURL).origin === extra.qaApiOrigin) {
      throw new Error('The QA backend cannot be the existing app backend.');
    }
    config.baseURL = extra.qaApiOrigin;
  } else if (!apiBaseURL) {
    throw new Error("Set the OnjiMart API URL for this build.");
  }
  const isPublic = PUBLIC_ROUTES.some(route => config.url?.includes(route));
  if (!isPublic && !config.headers.Authorization) {
    const token = await secureStorage.getItem('token') || await secureStorage.getItem('jwtToken');
    if (token) config.headers.Authorization = 'Bearer ' + token;
  }
  return config;
});

export default axiosInstance;
