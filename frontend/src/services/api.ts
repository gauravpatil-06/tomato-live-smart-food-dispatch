import axios from 'axios';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL?.replace(/\/$/, '') || 'http://localhost:8080';

export const TOKEN_STORAGE_KEY = 'tomato_live_token';
export const USER_STORAGE_KEY = 'tomato_live_user';

export const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  // No short client timeout so Render cold starts and slower connections complete cleanly.
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    if (status === 401) {
      const path = error?.config?.url || '';
      if (!path.includes('/api/auth/login') && !path.includes('/api/auth/signup')) {
        localStorage.removeItem(TOKEN_STORAGE_KEY);
        localStorage.removeItem(USER_STORAGE_KEY);
        window.dispatchEvent(new Event('tomato-auth-expired'));
      }
    }
    return Promise.reject(error);
  }
);
