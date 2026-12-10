import React, { createContext, useContext, useState, useCallback } from 'react';
import { api } from './api';
import type { AuthRequest, Plan } from '@/types';

interface AuthUser {
  email: string;
  name: string;
  plan: Plan;
}

interface AuthContextType {
  user: AuthUser | null;
  token: string | null;
  login: (data: AuthRequest) => Promise<void>;
  register: (data: AuthRequest) => Promise<void>;
  logout: () => void;
  updatePlan: (plan: Plan) => void;
}

function readStoredUser(): AuthUser | null {
  const savedUser = localStorage.getItem('user');
  if (!savedUser) return null;
  try {
    return JSON.parse(savedUser);
  } catch {
    localStorage.removeItem('user');
    return null;
  }
}

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(readStoredUser);
  const [token, setToken] = useState<string | null>(() => localStorage.getItem('token'));

  const login = useCallback(async (data: AuthRequest) => {
    const res = await api.auth.login(data);
    const authUser: AuthUser = { email: res.email, name: res.name, plan: res.plan };
    setToken(res.token);
    setUser(authUser);
    localStorage.setItem('token', res.token);
    localStorage.setItem('user', JSON.stringify(authUser));
  }, []);

  const register = useCallback(async (data: AuthRequest) => {
    await api.auth.register(data);
    await login(data);
  }, [login]);

  const logout = useCallback(() => {
    setToken(null);
    setUser(null);
    localStorage.removeItem('token');
    localStorage.removeItem('user');
  }, []);

  const updatePlan = useCallback((plan: Plan) => {
    setUser((prev) => {
      if (!prev) return prev;
      const updated = { ...prev, plan };
      localStorage.setItem('user', JSON.stringify(updated));
      return updated;
    });
  }, []);

  return (
    <AuthContext.Provider value={{ user, token, login, register, logout, updatePlan }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextType {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
