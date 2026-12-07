export interface ApiResponse<T> {
  success: boolean;
  message?: string;
  data?: T;
  errorCode?: string;
  fieldErrors?: Record<string, string>;
  timestamp: string;
}

export interface UserSummary {
  id: number;
  username: string;
  email: string;
  fullName: string;
  preferredLanguage: 'en' | 'hi' | 'mr';
  roles: string[];
  createdAt: string;
  lastLoginAt?: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInMs: number;
  user: UserSummary;
}

export interface HealthResponse {
  status: string;
  application: string;
  version: string;
  databaseHealthy: boolean;
  configuredProviders: Record<string, boolean>;
  timestamp: string;
}

export type Verdict =
  | 'SUPPORTED'
  | 'CONTRADICTED'
  | 'MISLEADING'
  | 'PARTIALLY_SUPPORTED'
  | 'INSUFFICIENT_EVIDENCE';

export type AnalysisStatus = 'PENDING' | 'PROCESSING' | 'WAITING_FOR_QUOTA' | 'COMPLETED' | 'FAILED';

export type PipelineStage =
  | 'QUEUED'
  | 'VALIDATING_INPUT'
  | 'EXTRACTING_CLAIMS'
  | 'RETRIEVING_EVIDENCE'
  | 'RANKING_EVIDENCE'
  | 'VERIFYING_CLAIMS'
  | 'GENERATING_REPORT'
  | 'WAITING_FOR_QUOTA'
  | 'COMPLETED'
  | 'FAILED';

export type ClaimType = 'FACTUAL' | 'OPINION' | 'PREDICTION' | 'SATIRE' | 'SUBJECTIVE';
export type SourceType = 'PRIMARY' | 'SECONDARY' | 'FACT_CHECK' | 'UNKNOWN';
export type EvidenceStance = 'SUPPORTING' | 'CONTRADICTING' | 'NEUTRAL' | 'CONTEXT';
export type CoverageLevel = 'HIGH' | 'MODERATE' | 'LIMITED' | 'NONE';

export interface AnalysisSubmissionResponse {
  analysisId: number;
  status: AnalysisStatus;
  currentStage: PipelineStage;
  createdAt: string;
}

export interface StageEventDto {
  stage: PipelineStage;
  status: AnalysisStatus;
  message?: string;
  createdAt: string;
}

export interface AnalysisStatusResponse {
  analysisId: number;
  status: AnalysisStatus;
  currentStage: PipelineStage;
  errorMessage?: string;
  processingMs?: number;
  quotaResumeAt?: string;
  quotaWaitDaily?: boolean;
  createdAt: string;
  updatedAt: string;
  events: StageEventDto[];
}

export interface EvidenceItemDto {
  id: number;
  url: string;
  domain: string;
  title?: string;
  publisher?: string;
  author?: string;
  publishedAt?: string;
  retrievedAt: string;
  snippet?: string;
  provider: string;
  sourceType: SourceType;
  stance: EvidenceStance;
  relevanceScore: number;
  cited: boolean;
  credibilityFactors?: Record<string, unknown>;
}

export interface ClaimEntitiesDto {
  people: string[];
  organizations: string[];
  locations: string[];
  dates: string[];
  quantities: string[];
}

export interface ClaimVerificationDto {
  claimId: number;
  claimIndex: number;
  originalClaim: string;
  normalizedClaim?: string;
  claimType: ClaimType;
  claimDate?: string;
  entities: ClaimEntitiesDto;
  searchQueries: string[];
  verdict: Verdict;
  explanation: string;
  supportingEvidenceIds: number[];
  contradictingEvidenceIds: number[];
  evidenceLimitations?: string;
  coverageLevel: CoverageLevel;
  coverageScore: number;
  coverageFactors?: Record<string, unknown>;
  verifiedAt?: string;
  evidence: EvidenceItemDto[];
}

export interface VerificationReportResponse {
  analysisId: number;
  inputType: string;
  originalText: string;
  detectedLanguage: string;
  reportLanguage: string;
  status: AnalysisStatus;
  currentStage: PipelineStage;
  overallVerdict?: Verdict;
  executiveSummary?: string;
  totalClaims: number;
  processingMs?: number;
  quotaResumeAt?: string;
  quotaWaitDaily?: boolean;
  evidenceRetrievedAt?: string;
  createdAt: string;
  updatedAt: string;
  errorMessage?: string;
  claims: ClaimVerificationDto[];
  events: StageEventDto[];
  sourceUrl?: string; originalFilename?: string; articleTitle?: string; articleAuthor?: string; articlePublishedAt?: string;
  inputLanguage?: string; extractedAt?: string; extractionWarnings?: string[]; pageReferences?: string[];
}

export interface IngestionPreview {
  inputType: 'URL' | 'IMAGE' | 'PDF'; text: string; sourceUrl?: string; filename?: string;
  title?: string; author?: string; publishedAt?: string; detectedLanguage: string; extractedAt: string;
  warnings: string[]; pageReferences: string[];
}

export interface HistoryItem {
  id: number; text: string; status: AnalysisStatus; verdict?: Verdict; language: string;
  createdAt: string; updatedAt: string; saved: boolean;
}
export interface HistoryPageData { items: HistoryItem[]; total: number; page: number; size: number; totalPages: number }
export interface DashboardData {
  total: number; completed: number; failed: number; pending: number; processing: number;
  supported: number; contradicted: number; partial: number; misleading: number; insufficient: number; saved: number;
  activity: { date: string; count: number }[]; recent: HistoryItem[];
}
