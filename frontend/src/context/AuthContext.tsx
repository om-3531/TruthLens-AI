import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { api, clearStoredTokens, getStoredTokens, setStoredTokens } from '@/lib/api';
import type { UserSummary } from '@/types/api';
import { AuthContext } from './auth-context';
import { useQueryClient } from '@tanstack/react-query';

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<UserSummary | null>(null);
  const [loading, setLoading] = useState<boolean>(() => Boolean(getStoredTokens().accessToken));

  const refreshUser = useCallback(async () => {
    const { accessToken } = getStoredTokens();
    if (!accessToken) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const profile = await api.me();
      setUser(profile);
    } catch {
      clearStoredTokens();
      queryClient.clear();
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, [queryClient]);

  useEffect(() => {
    refreshUser();
  }, [refreshUser]);

  const login = useCallback(async (usernameOrEmail: string, password: string) => {
    const res = await api.login({ usernameOrEmail, password });
    queryClient.clear();
    setStoredTokens(res.accessToken, res.refreshToken);
    setUser(res.user);
  }, [queryClient]);

  const register = useCallback(
    async (payload: {
      username: string;
      email: string;
      password: string;
      fullName: string;
      preferredLanguage?: 'en' | 'hi' | 'mr';
    }) => {
      const res = await api.register(payload);
      queryClient.clear();
      setStoredTokens(res.accessToken, res.refreshToken);
      setUser(res.user);
    },
    [queryClient]
  );

  const logout = useCallback(async () => {
    const { refreshToken } = getStoredTokens();
    try {
      if (refreshToken) {
        await api.logout(refreshToken);
      }
    } finally {
      clearStoredTokens();
      queryClient.clear();
      setUser(null);
    }
  }, [queryClient]);

  const isAdmin = Boolean(user?.roles.includes('ROLE_ADMIN'));

  const value = useMemo(
    () => ({ user, loading, isAdmin, login, register, logout, refreshUser }),
    [user, loading, isAdmin, login, register, logout, refreshUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
