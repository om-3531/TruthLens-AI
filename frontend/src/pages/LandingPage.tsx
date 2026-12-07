import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowRight, CheckCircle2, FileSearch, Globe, Lock, Network, ShieldCheck } from 'lucide-react';
import { api } from '@/lib/api';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';

const PIPELINE_FEATURES = [
  {
    icon: FileSearch,
    title: 'Claim-by-Claim Verification',
    description:
      'Breaks long articles into atomic factual claims, separating verifiable assertions from opinions, predictions, and satire.',
  },
  {
    icon: Globe,
    title: 'Evidence-Grounded Pipeline',
    description:
      'Retrieves external sources and existing fact-check reports before reasoning—never guessing verdicts from memory alone.',
  },
  {
    icon: Network,
    title: 'Source Credibility & Bias Split',
    description:
      'Evaluates primary vs. secondary evidence transparency and keeps linguistic manipulation analysis separate from factual truth.',
  },
  {
    icon: Lock,
    title: 'Security-First Architecture',
    description:
      'SSRF-protected URL ingestion, magic-byte upload checks, prompt-injection isolation, and BCrypt + JWT session security.',
  },
];

export function LandingPage() {
  const { data: health, isError } = useQuery({
    queryKey: ['health'],
    queryFn: api.health,
    retry: false,
  });

  return (
    <div className="min-h-screen bg-background text-foreground">
      <header className="border-b bg-card">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
          <Link to="/" className="flex items-center gap-2 font-semibold text-lg tracking-tight">
            <ShieldCheck className="h-6 w-6 text-primary" aria-hidden="true" />
            <span>TruthLens AI</span>
          </Link>
          <nav aria-label="Landing" className="flex items-center gap-3">
            <Link to="/methodology" className="text-sm text-muted-foreground hover:text-foreground px-2 py-1">
              Methodology
            </Link>
            <Link to="/login">
              <Button variant="ghost" size="sm">
                Sign in
              </Button>
            </Link>
            <Link to="/register">
              <Button size="sm">Get Started</Button>
            </Link>
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-14 sm:px-6 space-y-16">
        <section className="max-w-3xl space-y-6">
          <div className="flex flex-wrap items-center gap-2">
            <Badge>Evidence-Based Fact Checking</Badge>
            {health && (
              <Badge variant="supported" className="gap-1">
                <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                API {health.status} · DB {health.databaseHealthy ? 'Connected' : 'Degraded'}
              </Badge>
            )}
            {isError && <Badge variant="insufficient">Backend offline (start API on :8080)</Badge>}
          </div>

          <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">
            Verify claims with traceable evidence, not black-box AI guesses.
          </h1>
          <p className="text-base text-muted-foreground leading-relaxed">
            TruthLens AI decomposes articles, URLs, screenshots, and PDFs into verifiable factual
            claims, cross-checks external reporting and fact-check archives, and reports supporting
            and contradicting evidence with explicit coverage limitations.
          </p>

          <div className="flex flex-wrap gap-3">
            <Link to="/verify">
              <Button size="lg" className="gap-2">
                Open Verification Workspace
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Link>
            <Link to="/methodology">
              <Button variant="outline" size="lg">
                Read Methodology
              </Button>
            </Link>
          </div>
        </section>

        <section aria-labelledby="features-heading" className="space-y-6">
          <h2 id="features-heading" className="text-xl font-semibold tracking-tight">
            Platform Architecture
          </h2>
          <div className="grid gap-4 sm:grid-cols-2">
            {PIPELINE_FEATURES.map((feature) => {
              const Icon = feature.icon;
              return (
                <Card key={feature.title}>
                  <CardHeader>
                    <div className="mb-2 flex h-9 w-9 items-center justify-center rounded-md bg-primary/10 text-primary">
                      <Icon className="h-5 w-5" aria-hidden="true" />
                    </div>
                    <CardTitle>{feature.title}</CardTitle>
                    <CardDescription>{feature.description}</CardDescription>
                  </CardHeader>
                </Card>
              );
            })}
          </div>
        </section>

        <section aria-labelledby="verdict-scale-heading">
          <Card>
            <CardHeader>
              <CardTitle id="verdict-scale-heading">Standardized Verdict Taxonomy</CardTitle>
              <CardDescription>
                Claims are never marked false merely because supporting evidence was not found.
              </CardDescription>
            </CardHeader>
            <CardContent className="flex flex-wrap gap-2">
              <Badge variant="supported">Supported</Badge>
              <Badge variant="contradicted">Contradicted</Badge>
              <Badge variant="misleading">Misleading</Badge>
              <Badge variant="partial">Partially Supported</Badge>
              <Badge variant="insufficient">Insufficient Evidence</Badge>
            </CardContent>
          </Card>
        </section>
      </main>

      <footer className="border-t py-6 text-center text-sm text-muted-foreground">
        <div className="mx-auto max-w-6xl px-4 flex flex-wrap items-center justify-between gap-4">
          <span>TruthLens AI — Open-Source Evidence Verification Platform</span>
          <div className="flex gap-4">
            <Link to="/methodology" className="hover:text-foreground">
              Methodology
            </Link>
            <Link to="/privacy" className="hover:text-foreground">
              Privacy Policy
            </Link>
          </div>
        </div>
      </footer>
    </div>
  );
}

