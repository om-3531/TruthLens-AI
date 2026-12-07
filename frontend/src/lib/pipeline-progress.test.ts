import { describe, expect, it } from 'vitest';
import { pipelineStageStates } from './pipeline-progress';
import type { AnalysisStatusResponse, PipelineStage, StageEventDto } from '@/types/api';

const stages: PipelineStage[] = ['QUEUED', 'EXTRACTING_CLAIMS', 'VERIFYING_CLAIMS'];
const event = (stage: PipelineStage): StageEventDto => ({ stage, status: 'PROCESSING', createdAt: '2026-01-01T00:00:00Z' });
const status = (events: StageEventDto[], value: AnalysisStatusResponse['status']): AnalysisStatusResponse => ({
  analysisId: 1, status: value, currentStage: value === 'FAILED' ? 'FAILED' : 'VERIFYING_CLAIMS',
  createdAt: '', updatedAt: '', events,
});

describe('pipeline stage progress', () => {
  it('does not mark a stage that failed while running as completed', () => {
    expect(pipelineStageStates(status([event('QUEUED'), event('EXTRACTING_CLAIMS'), event('FAILED')], 'FAILED'), stages))
      .toEqual(['completed', 'failed', 'pending']);
  });
  it('ignores completed-looking events from previous attempts after a retry', () => {
    expect(pipelineStageStates(status([event('QUEUED'), event('EXTRACTING_CLAIMS'), event('VERIFYING_CLAIMS'), event('FAILED'), event('QUEUED')], 'PENDING'), stages))
      .toEqual(['current', 'pending', 'pending']);
  });
  it('marks only entered stages as completed on success', () => {
    expect(pipelineStageStates(status([event('QUEUED'), event('EXTRACTING_CLAIMS'), event('COMPLETED')], 'COMPLETED'), stages))
      .toEqual(['completed', 'completed', 'pending']);
  });
});
