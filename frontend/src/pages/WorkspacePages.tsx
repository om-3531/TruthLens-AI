import { Link } from 'react-router-dom';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';

function PhaseModuleCard({
  title,
  description,
  phaseLabel,
  actionTo,
  actionLabel,
}: {
  title: string;
  description: string;
  phaseLabel: string;
  actionTo?: string;
  actionLabel?: string;
}) {
  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">{title}</h1>
          <p className="text-sm text-muted-foreground">{description}</p>
        </div>
        <Badge variant="secondary">{phaseLabel}</Badge>
      </div>
      <Card>
        <CardHeader>
          <CardTitle>Module Foundation Ready</CardTitle>
          <CardDescription>
            UI routing and database schema are in place. Backend pipeline endpoints for this view are
            scheduled in {phaseLabel}—no synthetic or placeholder results are shown.
          </CardDescription>
        </CardHeader>
        {actionTo && actionLabel && (
          <CardContent>
            <Link to={actionTo}>
              <Button variant="outline">{actionLabel}</Button>
            </Link>
          </CardContent>
        )}
      </Card>
    </div>
  );
}

export { DashboardPage, HistoryPage, SavedReportsPage } from './WorkspaceDataPages';

export function EvidenceGraphPage() {
  return (
    <PhaseModuleCard
      title="Evidence Comparison Graph"
      description="Interactive graph linking extracted claims, supporting sources, contradicting sources, and fact checks."
      phaseLabel="Phase 5"
    />
  );
}

export function AnalyticsPage() {
  return (
    <PhaseModuleCard
      title="Personal Analytics"
      description="Real database-backed verdict trends, language distribution, and verification activity."
      phaseLabel="Phase 3"
    />
  );
}

export function AdminPage() {
  return (
    <PhaseModuleCard
      title="Admin Dashboard"
      description="User management, API usage telemetry, rate-limit metrics, and feedback moderation."
      phaseLabel="Phase 7"
    />
  );
}

export function MethodologyPage() {
  return (
    <div className="space-y-6 max-w-3xl">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Methodology & Evidence Coverage</h1>
        <p className="text-sm text-muted-foreground">
          How TruthLens AI verifies factual claims without hallucinated citations or arbitrary scores.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>15-Stage Verification Pipeline</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3 text-sm text-muted-foreground leading-relaxed">
          <p>
            1. Validate input and extract clean text (SSRF-hardened URL fetch, PDFBox, or OCR).
          </p>
          <p>
            2. Detect language (English, Hindi, Marathi) and decompose content into atomic factual
            claims, separating opinions, predictions, and satire.
          </p>
          <p>
            3. Query Google Fact Check Tools API and configurable web search providers, deduplicate
            canonical URLs, and inspect primary vs. secondary source transparency.
          </p>
          <p>
            4. Generate structured JSON verdicts grounded strictly in retrieved evidence and validate
            that every cited URL exists in the retrieved evidence set.
          </p>
          <p>
            5. Keep linguistic bias and manipulation detection strictly separate from factual
            verification verdicts.
          </p>
        </CardContent>
      </Card>
    </div>
  );
}

export function PrivacyPage() {
  return (
    <div className="space-y-6 max-w-3xl">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Privacy Policy</h1>
        <p className="text-sm text-muted-foreground">
          Data handling and security commitments for TruthLens AI.
        </p>
      </div>
      <Card>
        <CardContent className="pt-6 space-y-3 text-sm text-muted-foreground leading-relaxed">
          <p>
            Submitted texts, URLs, and documents are used solely to extract claims and retrieve
            corroborating or contradicting public evidence. Sensitive credentials and API keys are
            stored strictly in server-side environment variables and never exposed to client apps or
            browser extensions.
          </p>
          <p>
            Users own their verification history and may delete their reports at any time.
          </p>
        </CardContent>
      </Card>
    </div>
  );
}

export function NotFoundPage() {
  return (
    <div className="min-h-[60vh] flex flex-col items-center justify-center text-center space-y-4">
      <h1 className="text-4xl font-bold tracking-tight">404</h1>
      <p className="text-muted-foreground">The requested page could not be found.</p>
      <Link to="/">
        <Button>Return home</Button>
      </Link>
    </div>
  );
}

