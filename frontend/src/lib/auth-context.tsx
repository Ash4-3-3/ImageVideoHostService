'use client';

import React, { createContext, useContext, useCallback, useSyncExternalStore } from 'react';
import { api } from './api';
import type { AuthRequest, Plan } from '@/types';

interface AuthUser {
  email: string;
  name: string;
  plan: Plan;
}

interface AuthSnapshot {
  user: AuthUser | null;
  token: string | null;
  isLoading: boolean;
}

interface AuthContextType extends AuthSnapshot {
  login: (data: AuthRequest) => Promise<void>;
  register: (data: AuthRequest) => Promise<void>;
  logout: () => void;
  updatePlan: (plan: Plan) => void;
}

const SERVER_SNAPSHOT: AuthSnapshot = { user: null, token: null, isLoading: true };
const listeners = new Set<() => void>();
let cachedRawUser: string | null | undefined;
let cachedRawToken: string | null | undefined;
let cachedSnapshot: AuthSnapshot = SERVER_SNAPSHOT;

function emitAuthChange() {
  listeners.forEach((listener) => listener());
}

function subscribeAuth(listener: () => void): () => void {
  listeners.add(listener);
  const onStorage = (e: StorageEvent) => {
    if (e.key === 'user' || e.key === 'token' || e.key === null) {
      emitAuthChange();
    }
  };
  window.addEventListener('storage', onStorage);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('storage', onStorage);
  };
}

function getServerAuthSnapshot(): AuthSnapshot {
  return SERVER_SNAPSHOT;
}

function getClientAuthSnapshot(): AuthSnapshot {
  const rawUser = localStorage.getItem('user');
  const rawToken = localStorage.getItem('token');

  if (
    cachedSnapshot !== SERVER_SNAPSHOT &&
    rawUser === cachedRawUser &&
    rawToken === cachedRawToken
  ) {
    return cachedSnapshot;
  }

  let parsedUser: AuthUser | null = null;
  if (rawUser) {
    try {
      parsedUser = JSON.parse(rawUser);
    } catch {
      localStorage.removeItem('user');
    }
  }

  cachedRawUser = localStorage.getItem('user');
  cachedRawToken = rawToken;
  cachedSnapshot = { user: parsedUser, token: rawToken, isLoading: false };
  return cachedSnapshot;
}

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const { user, token, isLoading } = useSyncExternalStore(
    subscribeAuth,
    getClientAuthSnapshot,
    getServerAuthSnapshot
  );

  const login = useCallback(async (data: AuthRequest) => {
    const res = await api.auth.login(data);
    const authUser: AuthUser = { email: res.email, name: res.name, plan: res.plan };
    localStorage.setItem('token', res.token);
    localStorage.setItem('user', JSON.stringify(authUser));
    emitAuthChange();
  }, []);

  const register = useCallback(async (data: AuthRequest) => {
    await api.auth.register(data);
    await login(data);
  }, [login]);

  const logout = useCallback(() => {
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    emitAuthChange();
  }, []);

  const updatePlan = useCallback((plan: Plan) => {
    const current = getClientAuthSnapshot().user;
    if (!current) return;
    localStorage.setItem('user', JSON.stringify({ ...current, plan }));
    emitAuthChange();
  }, []);

  return (
    <AuthContext.Provider value={{ user, token, isLoading, login, register, logout, updatePlan }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextType {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
