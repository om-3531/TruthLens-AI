import { createContext, useContext } from 'react';
import type { UserSummary } from '@/types/api';

export interface AuthContextValue {
  user: UserSummary | null;
  loading: boolean;
  isAdmin: boolean;
  login: (usernameOrEmail: string, password: string) => Promise<void>;
  register: (payload: {
    username: string;
    email: string;
    password: string;
    fullName: string;
    preferredLanguage?: 'en' | 'hi' | 'mr';
  }) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}

