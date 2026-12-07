import { useEffect } from 'react';
import { BrowserRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/context/AuthContext';
import { ThemeProvider } from '@/context/ThemeContext';
import { AppShell } from '@/components/layout/AppShell';
import { LandingPage } from '@/pages/LandingPage';
import { LoginPage } from '@/pages/LoginPage';
import { RegisterPage } from '@/pages/RegisterPage';
import { ProfilePage } from '@/pages/ProfilePage';
import { SettingsPage } from '@/pages/SettingsPage';
import { VerifyNewsPage } from '@/pages/VerifyNewsPage';
import { ResultsPage } from '@/pages/ResultsPage';
import {
  AdminPage,
  AnalyticsPage,
  DashboardPage,
  EvidenceGraphPage,
  HistoryPage,
  MethodologyPage,
  NotFoundPage,
  PrivacyPage,
  SavedReportsPage,
} from '@/pages/WorkspacePages';

const queryClient = new QueryClient();

const ROUTE_TITLES: Record<string, string> = {
  '/': 'TruthLens AI — Evidence-Based Fact Checking',
  '/login': 'Sign in | TruthLens AI',
  '/register': 'Create Account | TruthLens AI',
  '/dashboard': 'Dashboard | TruthLens AI',
  '/verify': 'Verify News | TruthLens AI',
  '/results': 'Verification Report | TruthLens AI',
  '/graph': 'Evidence Graph | TruthLens AI',
  '/history': 'Analysis History | TruthLens AI',
  '/saved': 'Saved Reports | TruthLens AI',
  '/analytics': 'Analytics | TruthLens AI',
  '/profile': 'User Profile | TruthLens AI',
  '/settings': 'Settings | TruthLens AI',
  '/admin': 'Admin Dashboard | TruthLens AI',
  '/methodology': 'Methodology | TruthLens AI',
  '/privacy': 'Privacy Policy | TruthLens AI',
};

function DocumentTitleUpdater() {
  const { pathname } = useLocation();
  useEffect(() => {
    document.title = ROUTE_TITLES[pathname] ?? 'TruthLens AI';
  }, [pathname]);
  return null;
}

export function AppRoutes() {
  return (
    <>
      <DocumentTitleUpdater />
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />

        <Route element={<AppShell />}>
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/verify" element={<VerifyNewsPage />} />
          <Route path="/results" element={<ResultsPage />} />
          <Route path="/results/:id" element={<ResultsPage />} />
          <Route path="/graph" element={<EvidenceGraphPage />} />
          <Route path="/history" element={<HistoryPage />} />
          <Route path="/saved" element={<SavedReportsPage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="/methodology" element={<MethodologyPage />} />
          <Route path="/privacy" element={<PrivacyPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </>
  );
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        <AuthProvider>
          <BrowserRouter>
            <AppRoutes />
          </BrowserRouter>
        </AuthProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}

