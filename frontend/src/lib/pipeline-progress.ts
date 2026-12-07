import type { AnalysisStatusResponse, PipelineStage, StageEventDto } from '@/types/api';

export type StageState = 'pending' | 'current' | 'completed' | 'failed';

// Events mark entry into a stage, not its completion. Ignore events from older retries.
export function pipelineStageStates(status: AnalysisStatusResponse | null, stages: PipelineStage[]): StageState[] {
  if (!status) return stages.map(() => 'pending');
  let lastQueue = -1;
  status.events.forEach((event, index) => { if (event.stage === 'QUEUED') lastQueue = index; });
  const events: StageEventDto[] = status.events.slice(Math.max(0, lastQueue));
  const entered = new Set(events.map((event) => event.stage));
  const enteredIndexes = stages.map((stage, index) => entered.has(stage) ? index : -1);
  const latest = Math.max(-1, ...enteredIndexes);
  return stages.map((stage, index) => {
    if (!entered.has(stage)) return 'pending';
    if (status.status === 'COMPLETED' || index < latest) return 'completed';
    if (index === latest && status.status === 'FAILED') return 'failed';
    if (index === latest) return 'current';
    return 'pending';
  });
}
