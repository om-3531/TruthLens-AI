import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  ExternalLink,
  FileText,
  HelpCircle,
  Loader2,
  XCircle,
} from 'lucide-react';
import { api, ApiError } from '@/lib/api';
import type { ClaimVerificationDto, EvidenceItemDto, Verdict } from '@/types/api';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';

function verdictBadgeVariant(verdict?: Verdict) {
  switch (verdict) {
    case 'SUPPORTED':
      return 'supported' as const;
    case 'CONTRADICTED':
      return 'contradicted' as const;
    case 'MISLEADING':
      return 'misleading' as const;
    case 'PARTIALLY_SUPPORTED':
      return 'partial' as const;
    default:
      return 'insufficient' as const;
  }
}

function formatVerdictLabel(verdict?: Verdict) {
  if (!verdict) return 'Pending';
  return verdict
    .toLowerCase()
    .split('_')
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');
}

function EvidenceList({
  title,
  items,
  tone,
}: {
  title: string;
  items: EvidenceItemDto[];
  tone: 'support' | 'contradict' | 'neutral';
}) {
  if (items.length === 0) return null;

  const Icon =
    tone === 'support' ? CheckCircle2 : tone === 'contradict' ? XCircle : FileText;
  const iconColor =
    tone === 'support'
      ? 'text-emerald-600 dark:text-emerald-400'
      : tone === 'contradict'
        ? 'text-red-600 dark:text-red-400'
        : 'text-muted-foreground';

  return (
    <div className="space-y-2">
      <h4 className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
        <Icon className={`h-3.5 w-3.5 ${iconColor}`} aria-hidden="true" />
        <span>
          {title} ({items.length})
        </span>
      </h4>
      <ul className="space-y-2">
        {items.map((item) => (
          <li key={item.id} className="rounded-md border bg-background p-3 space-y-1.5 text-sm">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <a
                href={item.url}
                target="_blank"
                rel="noopener noreferrer"
                className="font-medium text-primary hover:underline inline-flex items-center gap-1"
              >
                <span>{item.title || item.url}</span>
                <ExternalLink className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              </a>
              <div className="flex flex-wrap gap-1.5">
                <Badge variant="secondary">{item.sourceType}</Badge>
                <Badge variant="default">{item.provider}</Badge>
                <Badge variant="secondary">{item.cited ? 'Used in verdict' : 'Retrieved, not cited'}</Badge>
              </div>
            </div>
            <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted-foreground">
              <span>Publisher: {item.publisher || item.domain}</span>
              {item.author && <span>Author: {item.author}</span>}
              <span>
                Published:{' '}
                {item.publishedAt
                  ? new Date(item.publishedAt).toLocaleDateString()
                  : 'Date unavailable'}
              </span>
              <span>Retrieved: {new Date(item.retrievedAt).toLocaleString()}</span>
            </div>
            <p className="text-xs text-muted-foreground">Search-result snippet only · source classification is a heuristic</p>
            {typeof item.credibilityFactors?.assessmentRelationship === 'string' && <p className="text-xs">Assessment: {item.credibilityFactors.assessmentRelationship.replaceAll('_', ' ')}</p>}
            {typeof item.credibilityFactors?.assessmentPassage === 'string' && item.credibilityFactors.assessmentPassage && <p className="text-xs text-muted-foreground">Relevant passage: {item.credibilityFactors.assessmentPassage}</p>}
            {typeof item.credibilityFactors?.assessmentReason === 'string' && <p className="text-xs text-muted-foreground">Reason: {item.credibilityFactors.assessmentReason}</p>}
            {typeof item.credibilityFactors?.temporalNote === 'string' && <p className="text-xs text-muted-foreground">Timing: {item.credibilityFactors.temporalNote}</p>}
            {item.snippet && <p className="text-xs text-muted-foreground leading-relaxed">{item.snippet}</p>}
          </li>
        ))}
      </ul>
    </div>
  );
}

function ClaimCard({ claim }: { claim: ClaimVerificationDto }) {
  const supporting = claim.evidence.filter((e) => claim.supportingEvidenceIds.includes(e.id));
  const contradicting = claim.evidence.filter((e) => claim.contradictingEvidenceIds.includes(e.id));
  const neutral = claim.evidence.filter(
    (e) => !claim.supportingEvidenceIds.includes(e.id) && !claim.contradictingEvidenceIds.includes(e.id)
  );

  const entityChips = [
    ...claim.entities.people,
    ...claim.entities.organizations,
    ...claim.entities.locations,
    ...claim.entities.dates,
    ...claim.entities.quantities,
  ];

  return (
    <Card>
      <CardHeader className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="secondary">Claim #{claim.claimIndex}</Badge>
            <Badge variant="secondary">{claim.claimType}</Badge>
          </div>
          <Badge variant={verdictBadgeVariant(claim.verdict)}>
            {formatVerdictLabel(claim.verdict)}
          </Badge>
        </div>

        <blockquote className="border-l-2 border-primary/50 pl-3 text-base font-medium leading-relaxed">
          {claim.originalClaim}
        </blockquote>

        {claim.normalizedClaim && claim.normalizedClaim !== claim.originalClaim && (
          <p className="text-xs text-muted-foreground">
            Search phrasing: {claim.normalizedClaim}
          </p>
        )}

        {entityChips.length > 0 && (
          <div className="flex flex-wrap gap-1.5">
            {entityChips.map((chip) => (
              <span
                key={chip}
                className="rounded bg-muted px-2 py-0.5 text-xs text-muted-foreground"
              >
                {chip}
              </span>
            ))}
          </div>
        )}
      </CardHeader>

      <CardContent className="space-y-4">
        <div className="space-y-1">
          <h3 className="text-sm font-semibold">Evidence-Grounded Reasoning</h3>
          <p className="text-sm text-muted-foreground leading-relaxed">{claim.explanation}</p>
        </div>

        {claim.evidenceLimitations && (
          <div className="rounded-md border border-amber-500/30 bg-amber-500/5 p-3 text-xs space-y-1">
            <div className="flex items-center gap-1.5 font-semibold text-amber-700 dark:text-amber-300">
              <AlertTriangle className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Evidence Limitations</span>
            </div>
            <p className="text-muted-foreground">{claim.evidenceLimitations}</p>
          </div>
        )}

        <div className="rounded-md border bg-muted/40 p-3 space-y-1.5">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <span className="font-semibold">Evidence summary</span>
            <span className="text-muted-foreground">
              {claim.evidence.length} source(s) retrieved
            </span>
          </div>
          <p className="text-xs">{supporting.length} cited supporting · {contradicting.length} cited contradicting · {neutral.length} retrieved, not cited</p>
          <p className="text-[11px] text-muted-foreground">
            Assessments use search snippets. Source classifications are heuristic; independence and authority are not verified. Publication dates may be missing and cached sources may be older than this report.
          </p>
        </div>

        <EvidenceList title="Supporting Evidence" items={supporting} tone="support" />
        <EvidenceList title="Contradicting Evidence" items={contradicting} tone="contradict" />
        <EvidenceList title="Retrieved Context (Un-cited)" items={neutral} tone="neutral" />

        {claim.evidence.length === 0 && (
          <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <HelpCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>No external sources were retrieved for this statement.</span>
          </div>
        )}

        {claim.verifiedAt && (
          <p className="text-xs text-muted-foreground pt-1">
            Verified at: {new Date(claim.verifiedAt).toLocaleString()}
          </p>
        )}
      </CardContent>
    </Card>
  );
}

export function ResultsPage() {
  const { id } = useParams<{ id?: string }>();
  const analysisId = id ? Number(id) : NaN;
  const navigate = useNavigate();
  const client = useQueryClient();
  const [notice, setNotice] = useState('');

  const { data: report, isLoading, error } = useQuery({
    queryKey: ['analysis-report', analysisId],
    queryFn: () => api.getAnalysisReport(analysisId),
    enabled: Number.isFinite(analysisId),
    refetchInterval: (query) => {
      const status = query.state.data?.status;
      return status === 'PENDING' || status === 'PROCESSING' || status === 'WAITING_FOR_QUOTA' ? 1000 : false;
    },
  });
  const bookmark = useQuery({ queryKey: ['bookmark', analysisId], queryFn: () => api.isBookmarked(analysisId), enabled: Number.isFinite(analysisId), retry: false });
  const providers = useQuery({ queryKey: ['report-providers', analysisId], queryFn: () => api.reportProviders(analysisId), enabled: Number.isFinite(analysisId), retry: false });
  const action = useMutation({ mutationFn: async (kind: string) => {
    if (kind === 'bookmark') { await api.bookmark(analysisId, !bookmark.data); return null; }
    if (kind === 'retry') return api.retryAnalysis(analysisId);
    return api.reverify(analysisId);
  }, onSuccess: (result) => { void client.invalidateQueries({ queryKey: ['bookmark', analysisId] }); void client.invalidateQueries({ queryKey: ['history'] }); void client.invalidateQueries({ queryKey: ['analysis-report', analysisId] }); setNotice('Updated successfully.'); if (result) navigate(`/results/${result.analysisId}`); }, onError: (err) => setNotice(err instanceof Error ? err.message : 'Action failed.') });

  if (!id || !Number.isFinite(analysisId)) {
    return (
      <div className="space-y-4 max-w-2xl">
        <h1 className="text-2xl font-bold tracking-tight">Verification Report</h1>
        <Card>
          <CardHeader>
            <CardTitle>No Report Selected</CardTitle>
            <CardDescription>
              Submit a news article or claim on the Verify News page to generate an evidence-grounded report.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Link to="/verify">
              <Button>Go to Verify News</Button>
            </Link>
          </CardContent>
        </Card>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="flex items-center gap-3 py-12 text-muted-foreground">
        <Loader2 className="h-5 w-5 animate-spin" aria-hidden="true" />
        <span>Loading verification report...</span>
      </div>
    );
  }

  if (error || !report) {
    const msg = error instanceof ApiError ? error.message : 'Unable to load verification report.';
    return (
      <Card className="max-w-xl border-destructive/40">
        <CardHeader>
          <CardTitle>Unable to Load Report</CardTitle>
          <CardDescription>{msg}</CardDescription>
        </CardHeader>
        <CardContent>
          <Link to="/verify">
            <Button variant="outline">Back to Verify News</Button>
          </Link>
        </CardContent>
      </Card>
    );
  }

  return (
    <div className="space-y-6 max-w-4xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link to="/verify" className="inline-flex items-center gap-1.5 text-sm text-muted-foreground hover:text-foreground">
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>Verify another article</span>
        </Link>
        <span className="text-xs text-muted-foreground">Report #{report.analysisId}</span>
      </div>

      <div className="flex flex-wrap gap-2">
        <Button variant="outline" disabled={action.isPending || bookmark.isLoading || !!bookmark.error} onClick={() => action.mutate('bookmark')}>{bookmark.data ? 'Remove bookmark' : 'Save report'}</Button>
        <Button variant="outline" onClick={() => { void navigator.clipboard.writeText(report.executiveSummary || report.originalText).then(() => setNotice('Summary copied.')).catch(() => setNotice('Unable to copy summary.')); }}>Copy summary</Button>
        {report.status === 'FAILED' && <Button variant="outline" disabled={action.isPending} onClick={() => action.mutate('retry')}>Retry</Button>}
        {report.status === 'COMPLETED' && <Button variant="outline" disabled={action.isPending} onClick={() => action.mutate('reverify')}>Reverify</Button>}
      </div>
      {notice && <p role="status" className="text-sm">{notice}</p>}

      <Card>
        <CardHeader className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h1 className="text-2xl font-bold tracking-tight">Verification Report</h1>
              <p className="text-xs text-muted-foreground mt-1">
                {report.totalClaims} extracted claim(s) · Language: {report.detectedLanguage.toUpperCase()}
                {report.processingMs ? ` · Processed in ${report.processingMs} ms` : ''}
              </p>
            </div>
            <Badge variant={verdictBadgeVariant(report.overallVerdict)}>
              {report.status === 'COMPLETED' ? formatVerdictLabel(report.overallVerdict) : report.status.replaceAll('_', ' ')}
            </Badge>
          </div>
          {report.executiveSummary && (
            <p className="text-sm text-muted-foreground leading-relaxed">{report.executiveSummary}</p>
          )}
          {report.inputType !== 'TEXT' && <div className="text-xs text-muted-foreground space-y-1"><p>Input: {report.inputType}{report.originalFilename ? ` · ${report.originalFilename}` : ''}{report.articleTitle ? ` · ${report.articleTitle}` : ''}</p>{report.articleAuthor && <p>Author: {report.articleAuthor}</p>}{report.articlePublishedAt && <p>Published: {new Date(report.articlePublishedAt).toLocaleString()}</p>}{report.sourceUrl && <p>Submitted source URL: {report.sourceUrl}</p>}{report.extractedAt && <p>Extracted at: {new Date(report.extractedAt).toLocaleString()}</p>}{report.pageReferences && report.pageReferences.length > 0 && <p>Extracted from: {report.pageReferences.join(', ')}</p>}{report.extractionWarnings?.map(w => <p key={w}>{w}</p>)}</div>}
          {report.evidenceRetrievedAt && (
            <p className="text-xs text-muted-foreground">
              Evidence retrieved at: {new Date(report.evidenceRetrievedAt).toLocaleString()}
            </p>
          )}
          {Array.isArray(providers.data) && providers.data.length > 0 && <p className="text-xs text-muted-foreground">Recorded providers: {providers.data.map((p) => p.model ? `${p.provider} (${p.model})` : p.provider).join(', ')}</p>}
        </CardHeader>
      </Card>

      {report.status === 'FAILED' && (
        <Card className="border-destructive/40 bg-destructive/5">
          <CardHeader>
            <CardTitle>Verification Failed</CardTitle>
            <CardDescription>{report.errorMessage || 'Pipeline interrupted.'}</CardDescription>
          </CardHeader>
        </Card>
      )}

      {report.status === 'WAITING_FOR_QUOTA' && (
        <Card className="border-amber-500/40 bg-amber-500/5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2"><Loader2 className="h-5 w-5 animate-spin" aria-hidden="true" />{report.quotaWaitDaily ? 'Daily AI quota exhausted' : 'Waiting for AI quota'}</CardTitle>
            <CardDescription>
              {report.quotaWaitDaily ? 'The provider daily allowance is unavailable.' : 'The provider is temporarily busy or its rolling allowance is full.'} This report will resume automatically; no manual retry is needed.
              {report.quotaResumeAt ? ` Estimated resume: ${new Date(report.quotaResumeAt).toLocaleString()}.` : ''}
            </CardDescription>
          </CardHeader>
          <CardContent className="text-sm text-muted-foreground">Current stage: {report.currentStage.replaceAll('_', ' ')}</CardContent>
        </Card>
      )}

      {report.status === 'COMPLETED' && <section aria-labelledby="claims-section-heading" className="space-y-4">
        <h2 id="claims-section-heading" className="text-lg font-semibold tracking-tight">
          Claim-by-Claim Breakdown
        </h2>
        {report.claims.length === 0 ? (
          <Card>
            <CardContent className="pt-6 text-sm text-muted-foreground">
              No verifiable claims were extracted yet.
            </CardContent>
          </Card>
        ) : (
          report.claims.map((claim) => <ClaimCard key={claim.claimId} claim={claim} />)
        )}
      </section>}

      <details className="rounded-lg border bg-card p-4">
        <summary className="cursor-pointer text-sm font-medium">
          Original Submitted Text &amp; Processing Audit Trail
        </summary>
        <div className="mt-4 space-y-4 text-xs text-muted-foreground">
          <p className="whitespace-pre-wrap rounded border bg-background p-3 text-foreground">
            {report.originalText}
          </p>
          <ul className="space-y-1">
            {report.events.map((ev, i) => (
              <li key={`${ev.stage}-${i}`}>
                <span className="font-mono text-foreground">{ev.stage}</span> — {ev.message} (
                {new Date(ev.createdAt).toLocaleTimeString()})
              </li>
            ))}
          </ul>
        </div>
      </details>
    </div>
  );
}

