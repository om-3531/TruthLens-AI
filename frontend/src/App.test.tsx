import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ThemeProvider } from '@/context/ThemeContext';
import { AuthProvider } from '@/context/AuthContext';
import { AppRoutes } from '@/App';

function renderAt(route: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        <AuthProvider>
          <MemoryRouter initialEntries={[route]}>
            <AppRoutes />
          </MemoryRouter>
        </AuthProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
}

describe('TruthLens AI Frontend Phase 1 & Phase 2', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        status: 200,
        json: async () => ({
          success: true,
          data: {
            status: 'UP',
            application: 'TruthLens AI',
            version: '0.1.0-SNAPSHOT',
            databaseHealthy: true,
            configuredProviders: { gemini: false },
            timestamp: new Date().toISOString(),
          },
          timestamp: new Date().toISOString(),
        }),
      })
    );
  });

  it('restores a quota wait on reload and updates when the report completes', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    let completed = false;
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      const data = url.endsWith('/auth/me')
        ? { id: 1, username: 'tester', fullName: 'Test User', email: 'test@example.test', preferredLanguage: 'en', roles: ['ROLE_USER'] }
        : url.endsWith('/bookmark') ? false : url.endsWith('/providers') ? [] : {
          analysisId: 77, inputType: 'TEXT', originalText: 'Example text', detectedLanguage: 'en', reportLanguage: 'en',
          status: completed ? 'COMPLETED' : 'WAITING_FOR_QUOTA', currentStage: completed ? 'COMPLETED' : 'WAITING_FOR_QUOTA',
          totalClaims: 0, claims: [], events: [], createdAt: new Date().toISOString(), updatedAt: new Date().toISOString(),
          ...(completed ? { overallVerdict: 'INSUFFICIENT_EVIDENCE' } : {}),
        };
      return { ok: true, status: 200, json: async () => ({ success: true, data }) };
    }));
    const first = renderAt('/results/77');
    expect(await screen.findByText('Waiting for AI quota')).toBeInTheDocument();
    expect(screen.getByText(/will resume automatically/i)).toBeInTheDocument();
    expect(screen.queryByText(/estimated resume/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Retry' })).not.toBeInTheDocument();
    first.unmount();
    renderAt('/results/77');
    expect(await screen.findByText('Waiting for AI quota')).toBeInTheDocument();
    completed = true;
    expect(await screen.findByText('Claim-by-Claim Breakdown', {}, { timeout: 5000 })).toBeInTheDocument();
  });

  it('renders landing page with evidence taxonomy', () => {
    renderAt('/');
    expect(
      screen.getByRole('heading', { name: /verify claims with traceable evidence/i })
    ).toBeInTheDocument();
    expect(screen.getByText('Insufficient Evidence')).toBeInTheDocument();
  });

  it('validates login form on submit without premature errors', () => {
    renderAt('/login');
    expect(screen.queryByText(/enter your username/i)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /sign in/i }));
    expect(screen.getByText(/enter your username or email address/i)).toBeInTheDocument();
    expect(screen.getByText(/enter your password/i)).toBeInTheDocument();
  });

  it('updates theme preference in settings', () => {
    renderAt('/settings');
    const darkRadio = screen.getByRole('radio', { name: /dark/i });
    fireEvent.click(darkRadio);
    expect(localStorage.getItem('truthlens-color-scheme')).toBe('dark');
    expect(document.documentElement.classList.contains('dark')).toBe(true);
  });

  it('renders custom 404 page on unknown routes', () => {
    renderAt('/does-not-exist');
    expect(screen.getByRole('heading', { name: '404' })).toBeInTheDocument();
  });

  it('renders an empty dashboard using real response fields', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => ({ ok: true, status: 200, json: async () => ({
      success: true, data: String(input).endsWith('/auth/me')
        ? { id: 10, username: 'tester', fullName: 'Test User', email: 'test@example.test', preferredLanguage: 'en', roles: ['ROLE_USER'] }
        : { total: 0, completed: 0, failed: 0, pending: 0, processing: 0, saved: 0, supported: 0, contradicted: 0, partial: 0, misleading: 0, insufficient: 0, activity: [], recent: [] },
    }) })));
    renderAt('/dashboard');
    expect(await screen.findByText(/no activity yet/i)).toBeInTheDocument();
    expect(screen.getByText(/no analyses yet/i)).toBeInTheDocument();
    expect(screen.getByText('Total analyses')).toBeInTheDocument();
  });

  it('validates a blank display name before profile update', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, json: async () => ({
      success: true, data: { id: 10, username: 'tester', fullName: 'Test User', email: 'test@example.test', preferredLanguage: 'en', roles: ['ROLE_USER'] },
    }) })));
    renderAt('/profile');
    const name = await screen.findByLabelText('Full name');
    fireEvent.change(name, { target: { value: '   ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText(/full name must be between 2 and 120/i)).toBeInTheDocument();
  });

  it('filters history and advances server-side pagination', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    const fetcher = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      void init;
      const url = String(input);
      return { ok: true, status: 200, json: async () => ({ success: true, data: url.endsWith('/auth/me')
        ? { id: 10, username: 'tester', fullName: 'Test User', email: 'test@example.test', preferredLanguage: 'en', roles: ['ROLE_USER'] }
        : { items: [{ id: 9, text: 'Example report', status: 'COMPLETED', language: 'en', createdAt: new Date().toISOString(), updatedAt: new Date().toISOString(), saved: false }], total: 11, page: 0, size: 10, totalPages: 2 } }) };
    });
    vi.stubGlobal('fetch', fetcher);
    renderAt('/history');
    expect(await screen.findByText('Example report')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Save report' }));
    await waitFor(() => expect(fetcher.mock.calls.some(([url, init]) => String(url).endsWith('/analyses/9/bookmark') && init?.method === 'PUT')).toBe(true));
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'moon' } });
    await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).includes('search=moon'))).toBe(true));
    fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'COMPLETED' } });
    await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).includes('status=COMPLETED'))).toBe(true));
    fireEvent.click(await screen.findByRole('button', { name: 'Next' }));
    await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).includes('page=1'))).toBe(true));
  });

  it('previews URL and file inputs without submitting a verification', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    const fetcher = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      return { ok: true, status: 200, json: async () => ({ success: true, data: url.endsWith('/auth/me')
        ? { id: 1, username: 'tester', fullName: 'Test User', email: 'test@example.test', preferredLanguage: 'en', roles: ['ROLE_USER'] }
        : { inputType: url.endsWith('/url') ? 'URL' : url.endsWith('/image') ? 'IMAGE' : 'PDF', text: 'Extracted fixture text suitable for editing.', title: 'Fixture article', filename: 'fixture', detectedLanguage: 'unknown', extractedAt: new Date().toISOString(), warnings: ['Review the extracted text.'], pageReferences: [] } }) };
    });
    vi.stubGlobal('fetch', fetcher); renderAt('/verify');
    await screen.findByText(/signed in as/i);
    fireEvent.click(screen.getByLabelText('News URL'));
    fireEvent.change(screen.getByLabelText('Article URL'), { target: { value: 'https://example.org/article' } });
    fireEvent.click(screen.getByRole('button', { name: 'Extract preview' }));
    expect(await screen.findByText('Fixture article')).toBeInTheDocument();
    expect(screen.getByLabelText('News text or claim')).toHaveValue('Extracted fixture text suitable for editing.');
    fireEvent.change(screen.getByLabelText('News text or claim'), { target: { value: 'User corrected the extracted fixture text.' } });
    fireEvent.click(screen.getByLabelText('Image'));
    fireEvent.change(screen.getByLabelText('Input language'), { target: { value: 'hi' } });
    fireEvent.change(screen.getByLabelText('Image file (PNG or JPEG)'), { target: { files: [new File(['x'], 'sample.png', { type: 'image/png' })] } });
    fireEvent.click(screen.getByRole('button', { name: 'Extract preview' }));
    await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).endsWith('/ingestion/image'))).toBe(true));
    fireEvent.click(screen.getByLabelText('PDF'));
    fireEvent.change(screen.getByLabelText('PDF document'), { target: { files: [new File(['x'], 'sample.pdf', { type: 'application/pdf' })] } });
    fireEvent.click(screen.getByRole('button', { name: 'Extract preview' }));
    await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).endsWith('/ingestion/pdf'))).toBe(true));
    expect(fetcher.mock.calls.some(([url]) => String(url).endsWith('/analyses'))).toBe(false);
  });

  it('submits verification text, tracks real stages, and navigates to report', async () => {
    localStorage.setItem('truthlens_access_token', 'test-jwt');
    localStorage.setItem('truthlens_refresh_token', 'test-refresh');

    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/auth/me')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            success: true,
            data: {
              id: 1,
              username: 'tester',
              email: 'tester@truthlens.test',
              fullName: 'Test User',
              preferredLanguage: 'en',
              roles: ['ROLE_USER'],
              createdAt: new Date().toISOString(),
            },
          }),
        };
      }
      if (url.endsWith('/analyses')) {
        return {
          ok: true,
          status: 202,
          json: async () => ({
            success: true,
            data: {
              analysisId: 99,
              status: 'PENDING',
              currentStage: 'QUEUED',
              createdAt: new Date().toISOString(),
            },
          }),
        };
      }
      if (url.endsWith('/analyses/99/status')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            success: true,
            data: {
              analysisId: 99,
              status: 'COMPLETED',
              currentStage: 'COMPLETED',
              createdAt: new Date().toISOString(),
              updatedAt: new Date().toISOString(),
              events: [
                { stage: 'QUEUED', status: 'PENDING', message: 'Queued', createdAt: new Date().toISOString() },
                { stage: 'COMPLETED', status: 'COMPLETED', message: 'Done', createdAt: new Date().toISOString() },
              ],
            },
          }),
        };
      }
      if (url.endsWith('/analyses/99')) {
        return {
          ok: true,
          status: 200,
          json: async () => ({
            success: true,
            data: {
              analysisId: 99,
              inputType: 'TEXT',
              originalText: 'ISRO launched Chandrayaan-3 in July 2023.',
              detectedLanguage: 'en',
              reportLanguage: 'en',
              status: 'COMPLETED',
              currentStage: 'COMPLETED',
              overallVerdict: 'SUPPORTED',
              executiveSummary: 'Analyzed 1 extracted statement(s). Overall assessment: SUPPORTED.',
              totalClaims: 1,
              processingMs: 420,
              evidenceRetrievedAt: new Date().toISOString(),
              createdAt: new Date().toISOString(),
              updatedAt: new Date().toISOString(),
              claims: [
                {
                  claimId: 1,
                  claimIndex: 1,
                  originalClaim: 'ISRO launched Chandrayaan-3 in July 2023.',
                  claimType: 'FACTUAL',
                  entities: { people: [], organizations: ['ISRO'], locations: [], dates: ['July 2023'], quantities: [] },
                  searchQueries: ['ISRO Chandrayaan-3 July 2023'],
                  verdict: 'SUPPORTED',
                  explanation: 'Official ISRO mission archive confirms July 2023 launch.',
                  supportingEvidenceIds: [7],
                  contradictingEvidenceIds: [],
                  evidenceLimitations: 'Verified against primary agency record.',
                  coverageLevel: 'MODERATE',
                  coverageScore: 0.65,
                  verifiedAt: new Date().toISOString(),
                  evidence: [
                    {
                      id: 7,
                      url: 'https://www.isro.gov.in/chandrayaan3',
                      domain: 'isro.gov.in',
                      title: 'Chandrayaan-3 Mission Overview',
                      publisher: 'ISRO',
                      publishedAt: '2023-07-14T00:00:00Z',
                      retrievedAt: new Date().toISOString(),
                      snippet: 'LVM3-M4 launched Chandrayaan-3 on 14 July 2023.',
                      provider: 'tavily',
                      sourceType: 'PRIMARY',
                      stance: 'SUPPORTING',
                      relevanceScore: 0.92,
                      cited: true,
                    },
                  ],
                },
              ],
              events: [],
            },
          }),
        };
      }
      return { ok: true, status: 200, json: async () => ({ success: true, data: {} }) };
    });

    vi.stubGlobal('fetch', fetchMock);
    renderAt('/verify');

    await waitFor(() => {
      expect(screen.getByText(/signed in as/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /example: scientific mission claim/i }));
    fireEvent.click(screen.getByRole('button', { name: /verify news/i }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /verification report/i })).toBeInTheDocument();
    });

    expect(screen.getByText('Chandrayaan-3 Mission Overview')).toBeInTheDocument();
    expect(screen.getByText(/supporting evidence \(1\)/i)).toBeInTheDocument();
    expect(screen.getByText(/1 cited supporting · 0 cited contradicting · 0 retrieved, not cited/i)).toBeInTheDocument();
    expect(screen.getByText(/independence and authority are not verified/i)).toBeInTheDocument();
    expect(screen.queryByText(/Evidence Coverage: MODERATE/i)).not.toBeInTheDocument();
    expect(screen.getByText(/official isro mission archive confirms july 2023 launch/i)).toBeInTheDocument();
  });
});
