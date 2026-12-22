import {
  AuthRequest,
  AuthResponse,
  ApiKey,
  ImageResponse,
  VideoResponse,
  CollectionResponse,
  TranscodeJobResponse,
  PlanInfo,
  UsageSummary,
  PagedResponse,
  PresignedUrlResponse,
  Plan,
  OrganizationResponse,
  OrganizationMemberResponse,
  OrganizationInviteResponse,
  MediaSettingsRequest,
  EmbedVideoResponse,
  SharedCollectionResponse,
  OrgRole,
  SocialConfigResponse,
  SocialAccountResponse,
  SocialConnectResponse,
  SocialPublishRequest,
  SocialPostResponse,
  SocialPlatform,
} from '@/types';

const API_BASE = import.meta.env.VITE_API_URL || 'http://localhost:8080';

function getToken(): string | null {
  return localStorage.getItem('token');
}

function getActiveOrgId(): string | null {
  try {
    return localStorage.getItem('activeOrgId');
  } catch {
    return null;
  }
}

function extractErrorMessage(raw: string, fallback: string): string {
  if (!raw) return fallback;
  try {
    const parsed = JSON.parse(raw);
    return parsed.message || parsed.error || fallback;
  } catch {
    return raw;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {}
): Promise<T> {
  const token = getToken();
  const headers: Record<string, string> = {
    ...(options.headers as Record<string, string>),
  };

  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const orgId = getActiveOrgId();
  if (orgId && !headers['X-Organization-Id']) {
    headers['X-Organization-Id'] = orgId;
  }

  // Don't set Content-Type for FormData (browser sets boundary)
  if (!(options.body instanceof FormData)) {
    headers['Content-Type'] = headers['Content-Type'] || 'application/json';
  }

  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
  });

  if (!res.ok) {
    const errorBody = await res.text().catch(() => '');
    throw new Error(extractErrorMessage(errorBody, `Request failed: ${res.status}`));
  }

  const text = await res.text();
  if (!text) return {} as T;

  const contentType = res.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    return JSON.parse(text);
  }
  try {
    return JSON.parse(text);
  } catch {
    return text as unknown as T;
  }
}

// ── Auth ──
export const api = {
  auth: {
    register: (data: AuthRequest) =>
      request<AuthResponse>('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify(data),
      }),

    login: (data: AuthRequest) =>
      request<AuthResponse>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify(data),
      }),

    getApiKeys: () =>
      request<ApiKey[]>('/api/auth/api-keys'),

    createApiKey: (name: string) =>
      request<ApiKey>('/api/auth/api-keys', {
        method: 'POST',
        body: JSON.stringify({ name }),
      }),

    revokeApiKey: (id: number) =>
      request<string>(`/api/auth/api-keys/${id}`, { method: 'DELETE' }),
  },

  // ── Images ──
  images: {
    list: (page = 0, size = 20) =>
      request<PagedResponse<ImageResponse>>(`/api/image/images?page=${page}&size=${size}`),

    search: (q: string, page = 0, size = 20) =>
      request<PagedResponse<ImageResponse>>(`/api/image/search?q=${encodeURIComponent(q)}&page=${page}&size=${size}`),

    get: (id: number) =>
      request<ImageResponse>(`/api/image/${id}`),

    viewUrl: (id: number, opts?: { w?: number; h?: number; format?: string; fit?: string; quality?: number }) => {
      const params = new URLSearchParams();
      if (opts?.w) params.set('w', String(opts.w));
      if (opts?.h) params.set('h', String(opts.h));
      if (opts?.format) params.set('format', opts.format);
      if (opts?.fit) params.set('fit', opts.fit);
      if (opts?.quality !== undefined) params.set('quality', String(opts.quality));
      const qs = params.toString();
      return `${API_BASE}/api/image/view/${id}${qs ? '?' + qs : ''}`;
    },

    updateSettings: (id: number, data: MediaSettingsRequest) =>
      request<ImageResponse>(`/api/image/${id}/settings`, {
        method: 'PUT',
        body: JSON.stringify(data),
      }),

    upload: (file: File, onProgress?: (pct: number) => void): Promise<ImageResponse> => {
      return new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        xhr.open('POST', `${API_BASE}/api/image/upload`);
        const token = getToken();
        if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
        const orgId = getActiveOrgId();
        if (orgId) xhr.setRequestHeader('X-Organization-Id', orgId);

        if (onProgress) {
          xhr.upload.addEventListener('progress', (e) => {
            if (e.lengthComputable) onProgress(Math.round((e.loaded / e.total) * 100));
          });
        }

        xhr.onload = () => {
          if (xhr.status >= 200 && xhr.status < 300) {
            resolve(JSON.parse(xhr.responseText));
          } else {
            reject(new Error(extractErrorMessage(xhr.responseText, `Upload failed: ${xhr.status}`)));
          }
        };
        xhr.onerror = () => reject(new Error('Network error during upload'));

        const fd = new FormData();
        fd.append('imageFile', file);
        xhr.send(fd);
      });
    },

    delete: (id: number) =>
      request<string>(`/api/image/delete/${id}`, { method: 'DELETE' }),

    getPresignedUrl: (id: number) =>
      request<PresignedUrlResponse>(`/api/image/presigned/${id}`),
  },

  // ── Videos ──
  videos: {
    list: (page = 0, size = 20) =>
      request<PagedResponse<VideoResponse>>(`/api/video/all?page=${page}&size=${size}`),

    get: (id: number) =>
      request<VideoResponse>(`/api/video/${id}`),

    search: (q: string, page = 0, size = 20) =>
      request<PagedResponse<VideoResponse>>(`/api/video/search?q=${encodeURIComponent(q)}&page=${page}&size=${size}`),

    streamUrl: (id: number) => `${API_BASE}/api/video/stream/${id}`,

    upload: (
      file: File,
      opts: { title?: string; description?: string },
      onProgress?: (pct: number) => void
    ): Promise<VideoResponse> => {
      return new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        xhr.open('POST', `${API_BASE}/api/video/upload`);
        const token = getToken();
        if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
        const orgId = getActiveOrgId();
        if (orgId) xhr.setRequestHeader('X-Organization-Id', orgId);

        if (onProgress) {
          xhr.upload.addEventListener('progress', (e) => {
            if (e.lengthComputable) onProgress(Math.round((e.loaded / e.total) * 100));
          });
        }

        xhr.onload = () => {
          if (xhr.status >= 200 && xhr.status < 300) {
            resolve(JSON.parse(xhr.responseText));
          } else {
            reject(new Error(extractErrorMessage(xhr.responseText, `Upload failed: ${xhr.status}`)));
          }
        };
        xhr.onerror = () => reject(new Error('Network error during upload'));

        const fd = new FormData();
        fd.append('videoFile', file);
        if (opts.title) fd.append('title', opts.title);
        if (opts.description) fd.append('description', opts.description);
        xhr.send(fd);
      });
    },

    updateMetadata: (id: number, title?: string, description?: string) => {
      const params = new URLSearchParams();
      if (title) params.set('title', title);
      if (description) params.set('description', description);
      return request<VideoResponse>(`/api/video/${id}/metadata?${params.toString()}`, { method: 'PUT' });
    },

    updateSettings: (id: number, data: MediaSettingsRequest) =>
      request<VideoResponse>(`/api/video/${id}/settings`, {
        method: 'PUT',
        body: JSON.stringify(data),
      }),

    delete: (id: number) =>
      request<string>(`/api/video/${id}`, { method: 'DELETE' }),

    submitTranscode: (id: number, renditions?: string[]) =>
      request<TranscodeJobResponse>(`/api/video/${id}/transcode`, {
        method: 'POST',
        body: JSON.stringify(renditions ? { renditions } : {}),
      }),

    getTranscodeStatus: (id: number) =>
      request<TranscodeJobResponse>(`/api/video/${id}/transcode/status`),

    hlsUrl: (id: number) => `${API_BASE}/api/video/${id}/hls`,

    dashUrl: (id: number) => `${API_BASE}/api/video/${id}/dash`,

    thumbnailUrl: (id: number) => `${API_BASE}/api/video/${id}/thumbnail`,

    getJobs: (page = 0, size = 20) =>
      request<PagedResponse<TranscodeJobResponse>>(`/api/video/jobs?page=${page}&size=${size}`),

    getPresignedUrl: (id: number) =>
      request<PresignedUrlResponse>(`/api/video/presigned/${id}`),
  },

  // ── Collections ──
  collections: {
    list: () =>
      request<CollectionResponse[]>('/collection/all'),

    get: (id: number) =>
      request<CollectionResponse>(`/collection/${id}`),

    create: (name: string, description?: string) =>
      request<CollectionResponse>('/collection/create', {
        method: 'POST',
        body: JSON.stringify(description ? { name, description } : { name }),
      }),

    getImages: (id: number) =>
      request<ImageResponse[]>(`/collection/${id}/images`),

    getVideos: (id: number) =>
      request<VideoResponse[]>(`/collection/${id}/videos`),

    addImage: (collectionId: number, imageId: number) =>
      request<string>(`/collection/${collectionId}/images/${imageId}`, { method: 'POST' }),

    removeImage: (collectionId: number, imageId: number) =>
      request<string>(`/collection/${collectionId}/images/${imageId}`, { method: 'DELETE' }),

    addVideo: (collectionId: number, videoId: number) =>
      request<string>(`/collection/${collectionId}/videos/${videoId}`, { method: 'POST' }),

    removeVideo: (collectionId: number, videoId: number) =>
      request<string>(`/collection/${collectionId}/videos/${videoId}`, { method: 'DELETE' }),

    toggleShare: (id: number, isPublic: boolean) =>
      request<CollectionResponse>(`/collection/${id}/share`, {
        method: 'PUT',
        body: JSON.stringify({ isPublic }),
      }),
  },

  // ── Organizations ──
  orgs: {
    list: () =>
      request<OrganizationResponse[]>('/api/orgs'),

    create: (data: { name: string; slug?: string; allowedEmbedDomains?: string }) =>
      request<OrganizationResponse>('/api/orgs', {
        method: 'POST',
        body: JSON.stringify(data),
      }),

    get: (id: number) =>
      request<OrganizationResponse>(`/api/orgs/${id}`),

    update: (id: number, data: { name?: string; allowedEmbedDomains?: string }) =>
      request<OrganizationResponse>(`/api/orgs/${id}`, {
        method: 'PUT',
        body: JSON.stringify(data),
      }),

    listMembers: (id: number) =>
      request<OrganizationMemberResponse[]>(`/api/orgs/${id}/members`),

    addMember: (id: number, email: string, role: OrgRole) =>
      request<OrganizationMemberResponse>(`/api/orgs/${id}/members`, {
        method: 'POST',
        body: JSON.stringify({ email, role }),
      }),

    updateMemberRole: (id: number, memberId: number, role: OrgRole) =>
      request<OrganizationMemberResponse>(`/api/orgs/${id}/members/${memberId}`, {
        method: 'PUT',
        body: JSON.stringify({ role }),
      }),

    removeMember: (id: number, memberId: number) =>
      request<Record<string, string>>(`/api/orgs/${id}/members/${memberId}`, { method: 'DELETE' }),

    createInvite: (id: number, role: OrgRole) =>
      request<OrganizationInviteResponse>(`/api/orgs/${id}/invites`, {
        method: 'POST',
        body: JSON.stringify({ role }),
      }),

    listInvites: (id: number) =>
      request<OrganizationInviteResponse[]>(`/api/orgs/${id}/invites`),

    getInvite: (token: string) =>
      request<OrganizationInviteResponse>(`/api/orgs/invites/${token}`),

    acceptInvite: (token: string) =>
      request<OrganizationResponse>(`/api/orgs/invites/${token}/accept`, { method: 'POST' }),
  },

  // ── Embeds & Public Collections ──
  embeds: {
    getVideo: (id: number) =>
      request<EmbedVideoResponse>(`/api/embed/video/${id}`),
  },

  publicCollections: {
    get: (shareToken: string) =>
      request<SharedCollectionResponse>(`/api/public/collections/${shareToken}`),
  },

  // ── Plans ──
  plans: {
    list: () =>
      request<PlanInfo[]>('/api/plans'),

    current: () =>
      request<UsageSummary>('/api/plans/current'),

    upgrade: (plan: Plan) =>
      request<Record<string, string>>(`/api/plans/upgrade?plan=${plan}`, { method: 'PUT' }),
  },

  // ── Usage ──
  usage: {
    summary: (from?: string, to?: string) => {
      const params = new URLSearchParams();
      if (from) params.set('from', from);
      if (to) params.set('to', to);
      const qs = params.toString();
      return request<UsageSummary>(`/api/usage/summary${qs ? '?' + qs : ''}`);
    },
  },

  // ── Social Studio ──
  social: {
    config: () =>
      request<SocialConfigResponse>('/api/social/config'),

    accounts: () =>
      request<SocialAccountResponse[]>('/api/social/accounts'),

    connect: (platform: SocialPlatform, opts?: { sandbox?: boolean; handle?: string }) =>
      request<SocialConnectResponse>(`/api/social/connect/${platform}`, {
        method: 'POST',
        body: JSON.stringify(opts || {}),
      }),

    disconnect: (id: number) =>
      request<Record<string, string>>(`/api/social/accounts/${id}`, { method: 'DELETE' }),

    publish: (data: SocialPublishRequest) =>
      request<SocialPostResponse>('/api/social/publish', {
        method: 'POST',
        body: JSON.stringify(data),
      }),

    posts: (page = 0, size = 20) =>
      request<PagedResponse<SocialPostResponse>>(`/api/social/posts?page=${page}&size=${size}`),

    retryTarget: (postId: number, targetId: number) =>
      request<SocialPostResponse>(`/api/social/posts/${postId}/targets/${targetId}/retry`, {
        method: 'POST',
      }),
  },
};
