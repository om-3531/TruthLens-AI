import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Clock, FileSearch, Loader2, RotateCcw, Trash2 } from 'lucide-react';
import { useAuth } from '@/context/auth-context';
import { api, ApiError } from '@/lib/api';
import type { AnalysisStatusResponse, IngestionPreview, PipelineStage } from '@/types/api';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Label } from '@/components/ui/label';
import { pipelineStageStates } from '@/lib/pipeline-progress';

const MIN_CHARS = 20;
const MAX_CHARS = 15000;

const ORDERED_STAGES: { stage: PipelineStage; label: string }[] = [
  { stage: 'QUEUED', label: 'Queued' },
  { stage: 'VALIDATING_INPUT', label: 'Validating input' },
  { stage: 'EXTRACTING_CLAIMS', label: 'Extracting factual claims' },
  { stage: 'RETRIEVING_EVIDENCE', label: 'Searching fact checks & web sources' },
  { stage: 'RANKING_EVIDENCE', label: 'Deduplicating & ranking sources' },
  { stage: 'VERIFYING_CLAIMS', label: 'Evaluating claims against evidence' },
  { stage: 'GENERATING_REPORT', label: 'Generating verification report' },
];

const EXAMPLE_INPUTS = [
  {
    label: 'Example: Scientific Mission Claim',
    text: 'ISRO launched the Chandrayaan-3 spacecraft in July 2023 and achieved a soft landing near the lunar south pole in August 2023.',
  },
  {
    label: 'Example: Fact + Opinion Mix',
    text: 'The Reserve Bank of India kept the repo rate unchanged at 6.5% in February 2024. Economists say this is the smartest policy decision of the decade.',
  },
  {
    label: 'Example: Unverified Viral Claim',
    text: 'A viral message claims that a new 5000-rupee currency note with a built-in GPS tracker will be released nationwide next Monday.',
  },
];

export function VerifyNewsPage() {
  const { user } = useAuth();
  const navigate = useNavigate();

  const [text, setText] = useState('');
  const [mode, setMode] = useState<'TEXT' | 'URL' | 'IMAGE' | 'PDF'>('TEXT');
  const [url, setUrl] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<IngestionPreview | null>(null);
  const [extracting, setExtracting] = useState(false);
  const [inputLanguage, setInputLanguage] = useState<'auto' | 'en' | 'hi' | 'mr'>('auto');
  const [reportLanguage, setReportLanguage] = useState<'en' | 'hi' | 'mr'>(
    user?.preferredLanguage || 'en'
  );
  const [touched, setTouched] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [activeAnalysisId, setActiveAnalysisId] = useState<number | null>(null);
  const [statusData, setStatusData] = useState<AnalysisStatusResponse | null>(null);

  const trimmedLen = text.trim().length;
  const validationError =
    touched && trimmedLen === 0
      ? 'Please enter news text or a claim to verify.'
      : touched && trimmedLen < MIN_CHARS
        ? `Enter at least ${MIN_CHARS} characters for reliable claim extraction.`
        : trimmedLen > MAX_CHARS
          ? `Input exceeds the ${MAX_CHARS.toLocaleString()} character limit.`
          : undefined;

  useEffect(() => {
    if (!activeAnalysisId) return;
    let cancelled = false;
    let timer: number | undefined;

    const poll = async () => {
      try {
        const res = await api.getAnalysisStatus(activeAnalysisId);
        if (cancelled) return;
        setStatusData(res);

        if (res.status === 'COMPLETED') {
          navigate(`/results/${activeAnalysisId}`);
          return;
        }
        if (res.status === 'FAILED') {
          return;
        }
        timer = window.setTimeout(poll, 750);
      } catch (err) {
        if (cancelled) return;
        setErrorMessage(err instanceof ApiError ? err.message : 'Lost connection while polling status.');
      }
    };

    poll();
    return () => {
      cancelled = true;
      if (timer) window.clearTimeout(timer);
    };
  }, [activeAnalysisId, navigate]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setTouched(true);
    setErrorMessage(null);

    if (trimmedLen < MIN_CHARS || trimmedLen > MAX_CHARS) {
      return;
    }
    if (mode !== 'TEXT' && !preview) { setErrorMessage('Extract and review the content before verification.'); return; }

    setSubmitting(true);
    setStatusData(null);
    try {
      const submission = await api.submitAnalysis({
        text: text.trim(),
        reportLanguage,
        inputType: mode,
        inputLanguage,
        sourceUrl: preview?.sourceUrl,
        originalFilename: preview?.filename,
        articleTitle: preview?.title?.slice(0, 500),
        articleAuthor: preview?.author?.slice(0, 255),
        articlePublishedAt: preview?.publishedAt?.slice(0, 100),
        extractedAt: preview?.extractedAt,
        extractionWarnings: preview?.warnings,
        pageReferences: preview?.pageReferences,
      });
      setActiveAnalysisId(submission.analysisId);
    } catch (err) {
      setErrorMessage(
        err instanceof ApiError
          ? err.message
          : 'Unable to submit verification request. Ensure you are signed in and the backend is running.'
      );
    } finally {
      setSubmitting(false);
    }
  }

  async function handleRetry() {
    if (!activeAnalysisId) return;
    setErrorMessage(null);
    try {
      const res = await api.retryAnalysis(activeAnalysisId);
      setStatusData({
        analysisId: res.analysisId,
        status: res.status,
        currentStage: res.currentStage,
        createdAt: res.createdAt,
        updatedAt: res.createdAt,
        events: [],
      });
      // Re-trigger polling by resetting ID cleanly
      setActiveAnalysisId(null);
      window.setTimeout(() => setActiveAnalysisId(res.analysisId), 50);
    } catch (err) {
      setErrorMessage(err instanceof ApiError ? err.message : 'Retry request failed.');
    }
  }

  function handleClear() {
    setText('');
    setTouched(false);
    setErrorMessage(null);
    setActiveAnalysisId(null);
    setStatusData(null);
    setFile(null); setUrl(''); setPreview(null);
  }

  async function handleExtract() {
    setErrorMessage(null); setPreview(null); setExtracting(true);
    try {
      let result: IngestionPreview;
      if (mode === 'URL') {
        let parsed: URL;
        try { parsed = new URL(url); } catch { throw new Error('Enter a valid HTTP or HTTPS article URL.'); }
        if (!['http:', 'https:'].includes(parsed.protocol)) throw new Error('Enter a valid HTTP or HTTPS article URL.');
        result = await api.previewUrl(url);
      } else {
        if (!file || (mode !== 'IMAGE' && mode !== 'PDF')) throw new Error('Choose a file to extract.');
        if (file.size > 10 * 1024 * 1024) throw new Error('File exceeds the 10 MB limit.');
        result = await api.previewFile(mode === 'IMAGE' ? 'image' : 'pdf', file, inputLanguage === 'auto' ? 'en' : inputLanguage);
      }
      setPreview(result); setText(result.text); setTouched(false);
    } catch (err) { setErrorMessage(err instanceof Error ? err.message : 'Content extraction failed.'); }
    finally { setExtracting(false); }
  }

  const stageStates = pipelineStageStates(statusData, ORDERED_STAGES.map((step) => step.stage));
  const progressValue = stageStates.filter((state) => state === 'completed').length;
  const eventStart = statusData?.events.map((event) => event.stage).lastIndexOf('QUEUED') ?? -1;
  const currentEvents = statusData?.events.slice(Math.max(0, eventStart)) ?? [];

  return (
    <div className="space-y-6 max-w-4xl">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Verify News</h1>
        <p className="text-sm text-muted-foreground">
          Submit a news article or claim to extract checkable statements and compare them against
          retrieved external evidence.
        </p>
      </div>

      {!user && (
        <Card className="border-amber-500/40 bg-amber-500/5">
          <CardContent className="pt-6 flex flex-wrap items-center justify-between gap-4">
            <p className="text-sm">
              Sign in to run evidence-based verification and store reports under your account.
            </p>
            <div className="flex gap-2">
              <Link to="/login">
                <Button size="sm">Sign in</Button>
              </Link>
              <Link to="/register">
                <Button variant="outline" size="sm">
                  Create account
                </Button>
              </Link>
            </div>
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle>Submit News Content</CardTitle>
          <CardDescription>
            User-submitted text is treated as untrusted input and decomposed into atomic claims
            before querying external sources.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            {errorMessage && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-md border border-destructive/40 bg-destructive/10 px-3 py-2.5 text-sm text-destructive"
              >
                <AlertCircle className="h-4 w-4 mt-0.5 shrink-0" aria-hidden="true" />
                <span>{errorMessage}</span>
              </div>
            )}

            <fieldset disabled={extracting} className="space-y-2"><legend className="text-sm font-medium">Input type</legend><div className="flex flex-wrap gap-3">{(['TEXT','URL','IMAGE','PDF'] as const).map(kind => <label key={kind} className="flex items-center gap-1.5 text-sm"><input type="radio" name="input-mode" checked={mode === kind} onChange={() => { setMode(kind); setText(''); setPreview(null); setFile(null); setErrorMessage(null); }}/>{kind === 'TEXT' ? 'Text' : kind === 'URL' ? 'News URL' : kind === 'IMAGE' ? 'Image' : 'PDF'}</label>)}</div></fieldset>
            <div className="space-y-1.5"><Label htmlFor="input-lang-select">Input language</Label><select id="input-lang-select" disabled={extracting} className="flex min-h-10 rounded-md border bg-background px-3 text-sm" value={inputLanguage} onChange={e => { setInputLanguage(e.target.value as 'auto' | 'en' | 'hi' | 'mr'); if (mode === 'IMAGE') setPreview(null); }}><option value="auto">Auto / unknown</option><option value="en">English</option><option value="hi">Hindi</option><option value="mr">Marathi</option></select>{mode === 'IMAGE' && <p className="text-xs text-muted-foreground">Select the image language for OCR. Auto uses English.</p>}</div>
            {mode === 'URL' && <div className="space-y-2"><Label htmlFor="article-url">Article URL</Label><input id="article-url" disabled={extracting} type="url" value={url} onChange={e => {setUrl(e.target.value); setPreview(null);}} className="w-full rounded-md border bg-background px-3 py-2" placeholder="https://example.org/article" /></div>}
            {(mode === 'IMAGE' || mode === 'PDF') && <div className="space-y-2 rounded-md border border-dashed p-4" onDragOver={e => e.preventDefault()} onDrop={e => {e.preventDefault(); if (!extracting) { setFile(e.dataTransfer.files[0] || null); setPreview(null); }}}><Label htmlFor="content-file">{mode === 'IMAGE' ? 'Image file (PNG or JPEG)' : 'PDF document'}</Label><input id="content-file" disabled={extracting} className="block w-full text-sm" type="file" accept={mode === 'IMAGE' ? 'image/png,image/jpeg' : 'application/pdf'} onChange={e => {setFile(e.target.files?.[0] || null); setPreview(null);}}/><p className="text-xs text-muted-foreground">Choose a file or drop it here. Maximum 10 MB.</p>{file && <p className="text-sm">{file.name}</p>}</div>}
            {mode !== 'TEXT' && <Button type="button" variant="outline" onClick={handleExtract} disabled={extracting || !user}>{extracting ? 'Extracting…' : 'Extract preview'}</Button>}
            {preview && <div role="status" className="rounded-md border p-3 text-sm space-y-1"><strong>Extracted preview</strong><p>{preview.title || preview.filename || preview.sourceUrl}</p>{preview.author && <p>Author: {preview.author}</p>}{preview.publishedAt && <p>Published: {preview.publishedAt}</p>}<p>Detected language: {preview.detectedLanguage}. Review and correct the text below.</p>{preview.pageReferences.length > 0 && <p>{preview.pageReferences.join(', ')}</p>}{preview.warnings.map(w => <p key={w} className="text-muted-foreground">{w}</p>)}</div>}

            <div className="space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <Label htmlFor="news-text-input">News text or claim</Label>
                <span className="text-xs text-muted-foreground tabular-nums">
                  {trimmedLen.toLocaleString()} / {MAX_CHARS.toLocaleString()} characters
                </span>
              </div>
              <p id="news-text-hint" className="text-xs text-muted-foreground">
                Minimum {MIN_CHARS} characters. Opinions and satire are separated from verifiable
                factual claims.
              </p>
              <textarea
                id="news-text-input"
                name="text"
                rows={7}
                required
                value={text}
                aria-invalid={Boolean(validationError)}
                aria-describedby={
                  validationError ? 'news-text-hint news-text-error' : 'news-text-hint'
                }
                onChange={(e) => setText(e.target.value)}
                onBlur={() => setTouched(true)}
                placeholder="Paste a news article excerpt, social media claim, or headline to verify..."
                className="flex w-full rounded-md border border-input bg-background px-3 py-2.5 text-base leading-relaxed ring-offset-background placeholder:text-muted-foreground aria-[invalid=true]:border-destructive"
              />
              {validationError && (
                <p id="news-text-error" className="text-xs text-destructive">
                  {validationError}
                </p>
              )}
            </div>

            {mode === 'TEXT' && <div className="space-y-2">
              <span className="block text-xs font-medium text-muted-foreground">
                Load clearly labeled example input (runs live pipeline on submit):
              </span>
              <div className="flex flex-wrap gap-2">
                {EXAMPLE_INPUTS.map((example) => (
                  <Button
                    key={example.label}
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => {
                      setText(example.text);
                      setTouched(false);
                      setErrorMessage(null);
                    }}
                  >
                    {example.label}
                  </Button>
                ))}
              </div>
            </div>}

            <div className="flex flex-wrap items-end justify-between gap-4 pt-2">
              <div className="space-y-1.5 w-full sm:w-56">
                <Label htmlFor="report-lang-select">Report language</Label>
                <select
                  id="report-lang-select"
                  value={reportLanguage}
                  onChange={(e) => setReportLanguage(e.target.value as 'en' | 'hi' | 'mr')}
                  className="flex min-h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm"
                >
                  <option value="en">English</option>
                  <option value="hi">Hindi (हिन्दी)</option>
                  <option value="mr">Marathi (मराठी)</option>
                </select>
                <p className="text-xs text-muted-foreground">Report language is saved, but report text is not fully localized yet.</p>
              </div>

              <div className="flex flex-wrap gap-2">
                <Button type="button" variant="outline" onClick={handleClear} disabled={submitting || extracting}>
                  <Trash2 className="h-4 w-4" aria-hidden="true" />
                  <span>Clear</span>
                </Button>
                <Button type="submit" disabled={submitting || extracting || !user}>
                  {submitting ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                      <span>Submitting...</span>
                    </>
                  ) : (
                    <>
                      <FileSearch className="h-4 w-4" aria-hidden="true" />
                      <span>Verify News</span>
                    </>
                  )}
                </Button>
              </div>
            </div>
          </form>
        </CardContent>
      </Card>

      {statusData && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <CardTitle>Verification Pipeline Status</CardTitle>
              <Badge variant={statusData.status === 'FAILED' ? 'contradicted' : 'default'}>
                {statusData.currentStage}
              </Badge>
            </div>
            <CardDescription role="status" aria-live="polite">
              {statusData.status === 'FAILED'
                ? statusData.errorMessage || 'Verification failed.'
                : `Analysis #${statusData.analysisId} — tracking actual backend processing stages.`}
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <progress
              className="truthlens-progress"
              value={progressValue}
              max={ORDERED_STAGES.length}
              aria-label="Verification progress"
            />

            <ol className="space-y-2 text-sm">
              {ORDERED_STAGES.map((step, index) => {
                const event = currentEvents.find((e) => e.stage === step.stage);
                const isCurrent = stageStates[index] === 'current';
                const isDone = stageStates[index] === 'completed';
                const isFailed = stageStates[index] === 'failed';

                return (
                  <li
                    key={step.stage}
                    className="flex items-center justify-between gap-3 rounded-md border px-3 py-2"
                  >
                    <div className="flex items-center gap-2.5">
                      {isDone ? (
                        <CheckCircle2 className="h-4 w-4 text-emerald-600 shrink-0" aria-hidden="true" />
                      ) : isFailed ? (
                        <AlertCircle className="h-4 w-4 text-destructive shrink-0" aria-hidden="true" />
                      ) : isCurrent ? (
                        <Loader2 className="h-4 w-4 text-primary animate-spin shrink-0" aria-hidden="true" />
                      ) : (
                        <Clock className="h-4 w-4 text-muted-foreground shrink-0" aria-hidden="true" />
                      )}
                      <span className={isDone || isCurrent ? 'font-medium' : 'text-muted-foreground'}>
                        {step.label}
                      </span>
                      <span className="sr-only">{isFailed ? 'Failed' : isDone ? 'Completed' : isCurrent ? 'In progress' : 'Not started'}</span>
                    </div>
                    {event && (
                      <span className="text-xs text-muted-foreground tabular-nums">
                        Started {new Date(event.createdAt).toLocaleTimeString()}
                      </span>
                    )}
                  </li>
                );
              })}
            </ol>

            {statusData.status === 'FAILED' && (
              <div className="flex flex-wrap gap-2 pt-2">
                <Button onClick={handleRetry} variant="outline" className="gap-2">
                  <RotateCcw className="h-4 w-4" aria-hidden="true" />
                  <span>Retry Verification</span>
                </Button>
              </div>
            )}

            {statusData.status === 'COMPLETED' && (
              <Link to={`/results/${statusData.analysisId}`}>
                <Button>Open Verification Report</Button>
              </Link>
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}

