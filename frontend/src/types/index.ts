// ── Auth ──
export interface AuthRequest {
  email: string;
  password: string;
  name?: string;
}

export interface AuthResponse {
  token: string;
  email: string;
  name: string;
  plan: Plan;
}

export type Plan = 'FREE' | 'PRO' | 'BUSINESS';

export interface User {
  id: number;
  email: string;
  name: string;
  role: 'USER' | 'ADMIN';
  plan: Plan;
  createdAt: string;
  updatedAt: string;
}

// ── API Keys ──
export interface ApiKey {
  id: number;
  name: string;
  keyValue: string;
  active: boolean;
  createdAt: string;
}

// ── Images ──
export interface ImageResponse {
  id: number;
  name: string;
  link: string;
  contentType: string;
  size: number;
  collectionName: string | null;
  createdAt: string;
  updatedAt: string;
}

// ── Videos ──
export interface VideoResponse {
  id: number;
  title: string;
  description: string | null;
  link: string;
  contentType: string;
  size: number;
  duration: number | null;
  collectionName: string | null;
  transcodeStatus: string | null;
  hlsPlaylistUrl: string | null;
  thumbnailUrl: string | null;
  createdAt: string;
  updatedAt: string;
}

// ── Collections ──
export interface CollectionResponse {
  id: number;
  name: string;
  description?: string | null;
  imageCount: number;
  videoCount: number;
  createdAt?: string;
}

// ── Transcode ──
export interface TranscodeJobResponse {
  id: number;
  videoId: number;
  status: string;
  renditions: string[];
  inputDurationSecs: number | null;
  processingTimeSecs: number | null;
  errorMessage: string | null;
  hlsPlaylistUrl: string | null;
  thumbnailUrl: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
}

// ── Plans ──
export interface PlanInfo {
  name: string;
  price: string;
  limits: Record<string, string>;
  features: string[];
}

// ── Usage ──
export interface QuotaUsage {
  used: number;
  limit: number;
  percentage: number;
}

export interface UsageSummary {
  plan: Plan;
  storage: QuotaUsage;
  bandwidth: QuotaUsage;
  transforms: QuotaUsage;
  periodFrom: string;
  periodTo: string;
}

// ── Pagination ──
export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

// ── Presigned URL ──
export interface PresignedUrlResponse {
  url: string;
  expiresInSeconds: number;
}
