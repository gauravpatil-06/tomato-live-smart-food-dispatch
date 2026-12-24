import React, { createContext, useContext, useEffect, useState } from 'react';
import { TOKEN_STORAGE_KEY, USER_STORAGE_KEY } from '../services/api';
import { authService, type LoginPayload, type SignupPayload } from '../services/authService';
import type { UserRole, UserSummary } from '../types';

interface AuthContextValue {
  user: UserSummary | null;
  token: string | null;
  isAuthenticated: boolean;
  login: (payload: LoginPayload) => Promise<UserSummary>;
  signup: (payload: SignupPayload) => Promise<UserSummary>;
  updateUserSummary: (patch: Partial<UserSummary>) => void;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredUser(): UserSummary | null {
  try {
    const raw = localStorage.getItem(USER_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as UserSummary) : null;
  } catch {
    return null;
  }
}

export function getHomePathForRole(role: UserRole): string {
  switch (role) {
    case 'CUSTOMER':
      return '/customer';
    case 'RESTAURANT':
      return '/restaurant';
    case 'RIDER':
      return '/rider';
    case 'ADMIN':
      return '/admin';
  }
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem(TOKEN_STORAGE_KEY));
  const [user, setUser] = useState<UserSummary | null>(() => readStoredUser());

  useEffect(() => {
    const handleExpired = () => {
      setToken(null);
      setUser(null);
    };
    window.addEventListener('tomato-auth-expired', handleExpired);
    return () => window.removeEventListener('tomato-auth-expired', handleExpired);
  }, []);

  useEffect(() => {
    if (!token) return;
    let active = true;
    authService
      .me()
      .then((freshUser) => {
        if (!active) return;
        localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(freshUser));
        setUser(freshUser);
      })
      .catch(() => {
        // Ignore transient errors; 401 interceptor handles expired sessions.
      });
    return () => {
      active = false;
    };
  }, [token]);

  const persistSession = (newToken: string, newUser: UserSummary) => {
    localStorage.setItem(TOKEN_STORAGE_KEY, newToken);
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(newUser));
    setToken(newToken);
    setUser(newUser);
  };

  const login = async (payload: LoginPayload): Promise<UserSummary> => {
    const res = await authService.login(payload);
    persistSession(res.token, res.user);
    return res.user;
  };

  const signup = async (payload: SignupPayload): Promise<UserSummary> => {
    const res = await authService.signup(payload);
    persistSession(res.token, res.user);
    return res.user;
  };

  const updateUserSummary = (patch: Partial<UserSummary>) => {
    setUser((prev) => {
      if (!prev) return prev;
      const merged = { ...prev, ...patch };
      localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(merged));
      return merged;
    });
  };

  const logout = () => {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(USER_STORAGE_KEY);
    setToken(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isAuthenticated: Boolean(token && user),
        login,
        signup,
        updateUserSummary,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
