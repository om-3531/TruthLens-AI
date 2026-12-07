import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, ApiError } from '@/lib/api';
import { useAuth } from '@/context/auth-context';
import type { HistoryItem } from '@/types/api';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

function errorText(error: unknown) { return error instanceof Error ? error.message : 'Something went wrong. Please try again.'; }
function label(value: string) { return value.replaceAll('_', ' ').toLowerCase(); }

export function DashboardPage() {
  const { user } = useAuth();
  const query = useQuery({ queryKey: ['dashboard'], queryFn: api.dashboard });
  if (query.isLoading) return <p role="status" className="animate-pulse">Loading your dashboard…</p>;
  if (query.error || !query.data) return <p role="alert">Unable to load dashboard: {errorText(query.error)}</p>;
  const data = query.data;
  const cards = [['Total analyses', data.total], ['Completed', data.completed], ['Failed', data.failed], ['Pending', data.pending], ['Processing', data.processing], ['Saved reports', data.saved]] as const;
  const verdicts = [['Supported', data.supported], ['Contradicted', data.contradicted], ['Partially supported', data.partial], ['Misleading', data.misleading], ['Insufficient evidence', data.insufficient]] as const;
  const max = Math.max(1, ...data.activity.map((x) => x.count));
  const verdictMax = Math.max(1, ...verdicts.map(([, value]) => value));
  return <div className="space-y-6">
    <div className="flex flex-wrap justify-between gap-4"><div><h1 className="text-2xl font-semibold">Welcome{user?.fullName ? `, ${user.fullName}` : ''}</h1><p className="text-sm text-muted-foreground">Your verification activity and evidence history.</p></div><Link to="/verify"><Button>New verification</Button></Link></div>
    <div className="grid gap-3 grid-cols-2 lg:grid-cols-3">{cards.map(([name, value]) => <Card key={name}><CardContent className="pt-5"><p className="text-sm text-muted-foreground">{name}</p><p className="text-3xl font-semibold">{value}</p></CardContent></Card>)}</div>
    <div className="grid gap-4 lg:grid-cols-2">
      <Card><CardHeader><CardTitle>Verification activity</CardTitle><p className="text-sm text-muted-foreground">Analyses created in the last 30 days</p></CardHeader><CardContent>{data.activity.length === 0 ? <p className="text-sm text-muted-foreground">No activity yet.</p> : <ul className="space-y-2" aria-label="Daily verification activity">{data.activity.map((d) => <li key={d.date} className="flex items-center gap-3 text-sm"><span className="w-24 shrink-0">{d.date}</span><span className="h-2 rounded bg-primary" style={{ width: `${Math.max(5, d.count / max * 60)}%` }} aria-hidden="true"/><span>{d.count}</span></li>)}</ul>}</CardContent></Card>
      <Card><CardHeader><CardTitle>Claim verdicts</CardTitle><p className="text-sm text-muted-foreground">Claims in completed analyses</p></CardHeader><CardContent><ul className="space-y-2" aria-label="Claim verdict distribution">{verdicts.map(([name, value]) => <li key={name} className="flex items-center gap-2 text-sm"><span className="w-36 shrink-0">{name}</span><span className="h-2 rounded bg-primary" style={{ width: `${value / verdictMax * 40}%` }} aria-hidden="true"/><strong>{value}</strong></li>)}</ul></CardContent></Card>
    </div>
    <Card><CardHeader><CardTitle>Recent verification activity</CardTitle></CardHeader><CardContent><ReportRows items={data.recent}/>{data.recent.length === 0 && <p className="text-sm text-muted-foreground">No analyses yet. Start your first verification.</p>}<div className="flex gap-4 mt-4 text-sm"><Link className="text-primary underline" to="/history">View history</Link><Link className="text-primary underline" to="/saved">Saved reports</Link></div></CardContent></Card>
  </div>;
}

function ReportRows({ items }: { items: HistoryItem[] }) {
  return <ul className="divide-y">{items.map(item => <li key={item.id} className="py-3 flex flex-wrap justify-between items-center gap-2"><div className="min-w-0 flex-1"><Link className="font-medium text-primary hover:underline break-words" to={`/results/${item.id}`}>{item.text.length > 140 ? item.text.slice(0, 140) + '…' : item.text}</Link><p className="text-xs text-muted-foreground mt-1">{new Date(item.createdAt).toLocaleString()} · {item.language.toUpperCase()} {item.status === 'COMPLETED' && item.verdict ? `· ${label(item.verdict)}` : ''} {item.saved ? '· Saved' : ''}</p></div><Badge variant={item.status === 'FAILED' ? 'contradicted' : 'secondary'}>{label(item.status)}</Badge></li>)}</ul>;
}

function History({ savedOnly }: { savedOnly: boolean }) {
  const [search, setSearch] = useState(''); const [debounced, setDebounced] = useState('');
  const [status, setStatus] = useState(''); const [verdict, setVerdict] = useState(''); const [language, setLanguage] = useState('');
  const [from, setFrom] = useState(''); const [to, setTo] = useState(''); const [sort, setSort] = useState('createdAt'); const [direction, setDirection] = useState('desc'); const [page, setPage] = useState(0);
  const [notice, setNotice] = useState(''); const navigate = useNavigate(); const client = useQueryClient();
  useEffect(() => { const timer = window.setTimeout(() => { setDebounced(search); setPage(0); }, 350); return () => window.clearTimeout(timer); }, [search]);
  const params = new URLSearchParams({ page: String(page), size: '10', sort, direction, saved: String(savedOnly) });
  for (const [key, value] of Object.entries({ search: debounced, status, verdict, language, from, to })) if (value) params.set(key, value);
  const query = useQuery({ queryKey: ['history', params.toString()], queryFn: () => api.history(params) });
  const change = useMutation({ mutationFn: async ({ item, action }: { item: HistoryItem; action: string }) => {
    if (action === 'bookmark') return api.bookmark(item.id, !item.saved);
    if (action === 'delete') return api.deleteAnalysis(item.id);
    if (action === 'retry') return api.retryAnalysis(item.id);
    return api.reverify(item.id);
  }, onSuccess: (result, variables) => { setNotice(variables.action === 'bookmark' ? 'Bookmark updated.' : variables.action === 'delete' ? 'Analysis deleted.' : 'Verification queued.'); void client.invalidateQueries({ queryKey: ['history'] }); void client.invalidateQueries({ queryKey: ['dashboard'] }); if (result && 'analysisId' in result) navigate(`/results/${result.analysisId}`); }, onError: (error) => setNotice(errorText(error)) });
  function action(item: HistoryItem, name: string) { if (name === 'delete' && !window.confirm('Delete this analysis and its report? This cannot be undone.')) return; setNotice(''); change.mutate({ item, action: name }); }
  const selectClass = 'rounded-md border bg-background px-2 py-2 text-sm';
  return <div className="space-y-5"><div><h1 className="text-2xl font-semibold">{savedOnly ? 'Saved reports' : 'Analysis history'}</h1><p className="text-sm text-muted-foreground">Search and revisit your own verification reports.</p></div>
    <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
      <label className="text-sm">Search<input className={`${selectClass} mt-1 w-full`} value={search} onChange={e => setSearch(e.target.value)} placeholder="Article or claim" /></label>
      <label className="text-sm">Status<select className={`${selectClass} mt-1 w-full`} value={status} onChange={e => {setStatus(e.target.value); setPage(0);}}><option value="">All statuses</option>{['PENDING','PROCESSING','COMPLETED','FAILED'].map(v => <option key={v} value={v}>{label(v)}</option>)}</select></label>
      <label className="text-sm">Claim verdict<select className={`${selectClass} mt-1 w-full`} value={verdict} onChange={e => {setVerdict(e.target.value); setPage(0);}}><option value="">All verdicts</option>{['SUPPORTED','CONTRADICTED','PARTIALLY_SUPPORTED','MISLEADING','INSUFFICIENT_EVIDENCE'].map(v => <option key={v} value={v}>{label(v)}</option>)}</select></label>
      <label className="text-sm">Report language<select className={`${selectClass} mt-1 w-full`} value={language} onChange={e => {setLanguage(e.target.value); setPage(0);}}><option value="">All languages</option><option value="en">English</option><option value="hi">Hindi</option><option value="mr">Marathi</option></select></label>
      <label className="text-sm">From date<input className={`${selectClass} mt-1 w-full`} type="date" value={from} onChange={e => {setFrom(e.target.value); setPage(0);}} /></label>
      <label className="text-sm">Through date<input className={`${selectClass} mt-1 w-full`} type="date" value={to} onChange={e => {setTo(e.target.value); setPage(0);}} /></label>
      <label className="text-sm">Sort by<select className={`${selectClass} mt-1 w-full`} value={sort} onChange={e => {setSort(e.target.value); setPage(0);}}><option value="createdAt">Created</option><option value="updatedAt">Updated</option></select></label>
      <label className="text-sm">Order<select className={`${selectClass} mt-1 w-full`} value={direction} onChange={e => {setDirection(e.target.value); setPage(0);}}><option value="desc">Newest first</option><option value="asc">Oldest first</option></select></label>
    </div>
    {notice && <p role="status" className="text-sm">{notice}</p>}
    {query.isLoading ? <p role="status" className="animate-pulse">Loading reports…</p> : query.error ? <p role="alert">{errorText(query.error)}</p> : !query.data?.items.length ? <Card><CardContent className="pt-6 text-sm text-muted-foreground">No reports match these filters.</CardContent></Card> : <div className="space-y-3">{query.data.items.map(item => <Card key={item.id}><CardContent className="pt-4 space-y-3"><ReportRows items={[item]}/><div className="flex flex-wrap gap-2"><Button size="sm" variant="outline" disabled={change.isPending} onClick={() => action(item,'bookmark')}>{item.saved ? 'Remove bookmark' : 'Save report'}</Button>{item.status === 'FAILED' && <Button size="sm" variant="outline" disabled={change.isPending} onClick={() => action(item,'retry')}>Retry</Button>}{item.status === 'COMPLETED' && <Button size="sm" variant="outline" disabled={change.isPending} onClick={() => action(item,'reverify')}>Reverify</Button>}<Button size="sm" variant="outline" disabled={change.isPending || item.status === 'PENDING' || item.status === 'PROCESSING'} onClick={() => action(item,'delete')}>Delete</Button></div></CardContent></Card>)}</div>}
    {query.data && <div className="flex items-center gap-3 text-sm"><Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button><span>Page {query.data.total === 0 ? 0 : page + 1} of {query.data.totalPages} · {query.data.total} reports</span><Button variant="outline" size="sm" disabled={page + 1 >= query.data.totalPages} onClick={() => setPage(page + 1)}>Next</Button></div>}
    {change.isError && change.error instanceof ApiError && <span className="sr-only">Request failed</span>}
  </div>;
}
export function HistoryPage() { return <History savedOnly={false}/>; }
export function SavedReportsPage() { return <History savedOnly/>; }
