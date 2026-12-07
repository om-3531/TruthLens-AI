import type {
  AnalysisStatusResponse,
  AnalysisSubmissionResponse,
  ApiResponse,
  AuthResponse,
  HealthResponse,
  UserSummary,
  VerificationReportResponse,
  DashboardData,
  HistoryPageData,
  IngestionPreview,
} from '@/types/api';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';

const ACCESS_TOKEN_KEY = 'truthlens_access_token';
const REFRESH_TOKEN_KEY = 'truthlens_refresh_token';

export function getStoredTokens() {
  return {
    accessToken: localStorage.getItem(ACCESS_TOKEN_KEY),
    refreshToken: localStorage.getItem(REFRESH_TOKEN_KEY),
  };
}

export function setStoredTokens(accessToken: string, refreshToken: string) {
  localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
  localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
}

export function clearStoredTokens() {
  localStorage.removeItem(ACCESS_TOKEN_KEY);
  localStorage.removeItem(REFRESH_TOKEN_KEY);
}

export class ApiError extends Error {
  status: number;
  errorCode?: string;
  fieldErrors?: Record<string, string>;

  constructor(message: string, status: number, errorCode?: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.errorCode = errorCode;
    this.fieldErrors = fieldErrors;
  }
}

async function request<T>(path: string, init: RequestInit = {}, allowRetry = true): Promise<T> {
  const { accessToken } = getStoredTokens();
  const headers = new Headers(init.headers);
  if (!headers.has('Content-Type') && init.body && !(init.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }
  if (accessToken) {
    headers.set('Authorization', `Bearer ${accessToken}`);
  }

  const response = await fetch(`${API_BASE}${path}`, { ...init, headers });

  if (response.status === 401 && allowRetry) {
    const refreshed = await tryRefreshToken();
    if (refreshed) {
      return request<T>(path, init, false);
    }
  }

  const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null;
  if (!response.ok || !payload?.success) {
    throw new ApiError(
      payload?.message || `Request failed (${response.status})`,
      response.status,
      payload?.errorCode,
      payload?.fieldErrors
    );
  }
  return payload.data as T;
}

let refreshInFlight: Promise<boolean> | null = null;

function tryRefreshToken(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = refreshTokenOnce().finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

async function refreshTokenOnce(): Promise<boolean> {
  const { refreshToken } = getStoredTokens();
  if (!refreshToken) return false;
  try {
    const res = await fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    });
    if (!res.ok) {
      clearStoredTokens();
      return false;
    }
    const payload = (await res.json()) as ApiResponse<AuthResponse>;
    if (payload.success && payload.data) {
      setStoredTokens(payload.data.accessToken, payload.data.refreshToken);
      return true;
    }
  } catch {
    // Network errors leave current session intact until explicit logout
  }
  return false;
}

export const api = {
  health: () => request<HealthResponse>('/health', {}, false),
  register: (body: {
    username: string;
    email: string;
    password: string;
    fullName: string;
    preferredLanguage?: 'en' | 'hi' | 'mr';
  }) => request<AuthResponse>('/auth/register', { method: 'POST', body: JSON.stringify(body) }, false),
  login: (body: { usernameOrEmail: string; password: string }) =>
    request<AuthResponse>('/auth/login', { method: 'POST', body: JSON.stringify(body) }, false),
  logout: (refreshToken: string) =>
    request<void>('/auth/logout', { method: 'POST', body: JSON.stringify({ refreshToken }) }, false),
  me: () => request<UserSummary>('/auth/me'),
  updateProfile: (body: { fullName: string; preferredLanguage: 'en' | 'hi' | 'mr' }) =>
    request<UserSummary>('/auth/me', { method: 'PUT', body: JSON.stringify(body) }),
  changePassword: (body: { currentPassword: string; newPassword: string }) =>
    request<void>('/auth/change-password', { method: 'POST', body: JSON.stringify(body) }),
  submitAnalysis: (body: { text: string; reportLanguage?: 'en' | 'hi' | 'mr'; inputType?: 'TEXT' | 'URL' | 'IMAGE' | 'PDF'; sourceUrl?: string; originalFilename?: string; articleTitle?: string; articleAuthor?: string; articlePublishedAt?: string; inputLanguage?: 'auto' | 'en' | 'hi' | 'mr'; extractedAt?: string; extractionWarnings?: string[]; pageReferences?: string[] }) =>
    request<AnalysisSubmissionResponse>('/analyses', { method: 'POST', body: JSON.stringify(body) }),
  previewUrl: (url: string) => request<IngestionPreview>('/ingestion/url', { method: 'POST', body: JSON.stringify({ url }) }),
  previewFile: (kind: 'image' | 'pdf', file: File, language: string) => {
    const body = new FormData(); body.append('file', file); if (kind === 'image') body.append('language', language);
    return request<IngestionPreview>(`/ingestion/${kind}`, { method: 'POST', body });
  },
  getAnalysisStatus: (id: number) => request<AnalysisStatusResponse>(`/analyses/${id}/status`),
  getAnalysisReport: (id: number) => request<VerificationReportResponse>(`/analyses/${id}`),
  retryAnalysis: (id: number) =>
    request<AnalysisSubmissionResponse>(`/analyses/${id}/retry`, { method: 'POST' }),
  dashboard: () => request<DashboardData>('/dashboard'),
  history: (params: URLSearchParams) => request<HistoryPageData>(`/analyses?${params.toString()}`),
  bookmark: (id: number, save: boolean) => request<void>(`/analyses/${id}/bookmark`, { method: save ? 'PUT' : 'DELETE' }),
  isBookmarked: (id: number) => request<boolean>(`/analyses/${id}/bookmark`),
  reportProviders: (id: number) => request<{ provider: string; model: string | null }[]>(`/analyses/${id}/providers`),
  deleteAnalysis: (id: number) => request<void>(`/analyses/${id}`, { method: 'DELETE' }),
  reverify: (id: number) => request<AnalysisSubmissionResponse>(`/analyses/${id}/reverify`, { method: 'POST' }),
};
