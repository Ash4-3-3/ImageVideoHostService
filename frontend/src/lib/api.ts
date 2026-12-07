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
} from '@/types';

const API_BASE = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080';

function getToken(): string | null {
  if (typeof window === 'undefined') return null;
  return localStorage.getItem('token');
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

    get: (id: number) =>
      request<ImageResponse>(`/api/image/${id}`),

    viewUrl: (id: number, opts?: { w?: number; h?: number; format?: string }) => {
      const params = new URLSearchParams();
      if (opts?.w) params.set('w', String(opts.w));
      if (opts?.h) params.set('h', String(opts.h));
      if (opts?.format) params.set('format', opts.format);
      const qs = params.toString();
      return `${API_BASE}/api/image/view/${id}${qs ? '?' + qs : ''}`;
    },

    upload: (file: File, onProgress?: (pct: number) => void): Promise<ImageResponse> => {
      return new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest();
        xhr.open('POST', `${API_BASE}/api/image/upload`);
        const token = getToken();
        if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);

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

    create: (name: string) =>
      request<CollectionResponse>('/collection/create', {
        method: 'POST',
        body: JSON.stringify({ name }),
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
};
