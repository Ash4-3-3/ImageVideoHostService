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
export type Visibility = 'PRIVATE' | 'UNLISTED' | 'PUBLIC';
export type OrgRole = 'OWNER' | 'ADMIN' | 'EDITOR' | 'VIEWER';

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
  width: number | null;
  height: number | null;
  checksumSha256: string | null;
  collectionName: string | null;
  visibility: Visibility;
  allowedEmbedDomains: string | null;
  organizationId: number | null;
  organizationName: string | null;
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
  width: number | null;
  height: number | null;
  videoCodec: string | null;
  audioCodec: string | null;
  renditions: string[];
  checksumSha256: string | null;
  collectionName: string | null;
  transcodeStatus: string | null;
  hlsPlaylistUrl: string | null;
  dashManifestUrl: string | null;
  thumbnailUrl: string | null;
  visibility: Visibility;
  allowedEmbedDomains: string | null;
  organizationId: number | null;
  organizationName: string | null;
  createdAt: string;
  updatedAt: string;
}

// ── Collections ──
export interface CollectionResponse {
  id: number;
  name: string;
  description: string | null;
  imageCount: number;
  videoCount: number;
  shareToken: string | null;
  isPublic: boolean;
  organizationId: number | null;
  organizationName: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}

// ── Organizations ──
export interface OrganizationResponse {
  id: number;
  name: string;
  slug: string;
  allowedEmbedDomains: string | null;
  ownerEmail: string | null;
  ownerPlan: Plan;
  myRole: OrgRole;
  memberCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface OrganizationMemberResponse {
  id: number;
  userId: number;
  name: string;
  email: string;
  role: OrgRole;
  joinedAt: string;
}

export interface OrganizationInviteResponse {
  id: number;
  organizationId: number;
  organizationName: string;
  token: string;
  role: OrgRole;
  createdByEmail: string | null;
  createdAt: string;
  expiresAt: string;
  acceptedByEmail: string | null;
  acceptedAt: string | null;
}

export interface MediaSettingsRequest {
  visibility?: Visibility;
  allowedEmbedDomains?: string;
}

export interface EmbedVideoResponse {
  id: number;
  title: string;
  description: string | null;
  streamUrl: string;
  hlsPlaylistUrl: string | null;
  dashManifestUrl: string | null;
  thumbnailUrl: string | null;
  renditions: string[];
  duration: number | null;
  width: number | null;
  height: number | null;
  visibility: Visibility;
  allowedEmbedDomains: string | null;
  organizationName: string | null;
}

export interface SharedCollectionResponse {
  id: number;
  name: string;
  description: string | null;
  ownerName: string | null;
  organizationName: string | null;
  images: ImageResponse[];
  videos: VideoResponse[];
  createdAt: string | null;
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
  dashManifestUrl: string | null;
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

// ── Social Publishing ──
export type SocialPlatform = 'YOUTUBE' | 'INSTAGRAM' | 'TIKTOK' | 'X';
export type SocialPostFormat = 'SHORT' | 'REEL' | 'TIKTOK' | 'POST';
export type SocialPublishStatus = 'QUEUED' | 'PREPARING' | 'PUBLISHING' | 'PUBLISHED' | 'FAILED';

export interface SocialConfigResponse {
  mockMode: boolean;
  configuredPlatforms: Record<SocialPlatform, boolean>;
}

export interface SocialAccountResponse {
  id: number;
  platform: SocialPlatform;
  accountHandle: string;
  displayName: string | null;
  externalAccountId: string;
  sandbox: boolean;
  active: boolean;
  organizationId: number | null;
  tokenExpiresAt: string | null;
  createdAt: string;
}

export interface SocialConnectResponse {
  sandboxConnected: boolean;
  authorizationUrl: string | null;
  account: SocialAccountResponse | null;
}

export interface SocialPublishRequest {
  mediaType: 'IMAGE' | 'VIDEO';
  mediaId: number;
  caption?: string;
  hashtags?: string;
  verticalFormat9x16?: boolean;
  verticalCropMode?: 'blur' | 'crop';
  targets: {
    accountId: number;
    postFormat?: SocialPostFormat;
    customCaption?: string;
  }[];
}

export interface SocialPostTargetResponse {
  id: number;
  accountId: number;
  accountHandle: string;
  platform: SocialPlatform;
  postFormat: SocialPostFormat;
  customCaption: string | null;
  status: SocialPublishStatus;
  externalPostId: string | null;
  externalPostUrl: string | null;
  errorMessage: string | null;
  publishedAt: string | null;
}

export interface SocialPostResponse {
  id: number;
  mediaType: 'IMAGE' | 'VIDEO';
  mediaId: number;
  mediaTitle: string | null;
  caption: string | null;
  hashtags: string | null;
  verticalFormat9x16: boolean;
  verticalCropMode: string | null;
  verticalStorageKey: string | null;
  organizationId: number | null;
  createdAt: string;
  targets: SocialPostTargetResponse[];
}
