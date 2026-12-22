import { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDate, formatDuration } from '@/lib/utils';
import type { VideoResponse, PagedResponse } from '@/types';
import MetadataModal from '@/components/media/MetadataModal';
import PublishToSocialsModal from '@/components/social/PublishToSocialsModal';
import type { MediaSelection } from '@/components/social/SocialPublishComposer';
import { Video, Trash2, Search, Info, Share2 } from 'lucide-react';

export default function VideosPage() {
  const [data, setData] = useState<PagedResponse<VideoResponse> | null>(null);
  const [inspectVideo, setInspectVideo] = useState<VideoResponse | null>(null);
  const [socialMedia, setSocialMedia] = useState<MediaSelection | null>(null);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  const load = useCallback(async (p: number, q?: string) => {
    setLoading(true);
    try {
      const res = q
        ? await api.videos.search(q, p, 20)
        : await api.videos.list(p, 20);
      setData(res);
    } catch {
      toast.error('Failed to load videos');
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const res = search
          ? await api.videos.search(search, page, 20)
          : await api.videos.list(page, 20);
        if (!cancelled) setData(res);
      } catch {
        if (!cancelled) toast.error('Failed to load videos');
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => { cancelled = true; };
  }, [page, search, toast]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    setPage(0);
    load(0, search || undefined);
  };

  const handleDelete = async (id: number) => {
    if (!confirm('Delete this video?')) return;
    try {
      await api.videos.delete(id);
      toast.success('Video deleted');
      load(page, search || undefined);
    } catch {
      toast.error('Failed to delete video');
    }
  };

  const statusBadge = (status: string | null) => {
    if (!status) return null;
    const cls = status === 'COMPLETED' ? 'success' : status === 'FAILED' ? 'error' : status === 'PROCESSING' ? 'warning' : 'info';
    return <span className={`badge badge-${cls}`}>{status}</span>;
  };

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Videos</h1>
          <p className="subtitle">{data ? `${data.totalElements} videos` : 'Loading...'}</p>
        </div>
        <form onSubmit={handleSearch} className="search-bar">
          <Search size={16} />
          <input
            placeholder="Search videos..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </form>
      </div>

      {loading && !data ? (
        <div className="page-loading"><div className="spinner" /></div>
      ) : data && data.content.length === 0 ? (
        <div className="empty-state">
          <Video size={48} />
          <h3>No videos yet</h3>
          <p>Upload your first video to get started</p>
        </div>
      ) : (
        <>
          <div className="media-grid">
            {data?.content.map((vid) => (
              <Link key={vid.id} to={`/player/${vid.id}`} className="media-card">
                <div className="media-card-thumb">
                  {vid.thumbnailUrl ? (
                    <img src={vid.thumbnailUrl} alt={vid.title} loading="lazy" />
                  ) : (
                    <div style={{
                      width: '100%', height: '100%', display: 'flex',
                      alignItems: 'center', justifyContent: 'center',
                      color: 'var(--color-text-tertiary)'
                    }}>
                      <Video size={32} />
                    </div>
                  )}
                  {vid.duration != null && (
                    <div className="media-card-duration">{formatDuration(vid.duration)}</div>
                  )}
                  {vid.transcodeStatus && (
                    <div className="media-card-status">{statusBadge(vid.transcodeStatus)}</div>
                  )}
                </div>
                <div className="media-card-actions">
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Publish to Socials"
                    onClick={(e) => {
                      e.preventDefault();
                      e.stopPropagation();
                      setSocialMedia({ type: 'VIDEO', id: vid.id, title: vid.title });
                    }}
                  >
                    <Share2 />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="View metadata"
                    onClick={(e) => {
                      e.preventDefault();
                      e.stopPropagation();
                      setInspectVideo(vid);
                    }}
                  >
                    <Info />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Delete"
                    onClick={(e) => { e.preventDefault(); e.stopPropagation(); handleDelete(vid.id); }}
                  >
                    <Trash2 />
                  </button>
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{vid.title}</div>
                  <div className="media-card-meta">
                    <span>
                      {formatBytes(vid.size)}
                      {vid.width && vid.height ? ` · ${vid.width}×${vid.height}` : ''}
                    </span>
                    <span>{formatDate(vid.createdAt)}</span>
                  </div>
                  <div style={{ marginTop: 6, display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <span className={`badge ${vid.visibility === 'PRIVATE' ? 'badge-warning' : vid.visibility === 'PUBLIC' ? 'badge-success' : 'badge-info'}`} style={{ fontSize: 10 }}>
                      {vid.visibility || 'UNLISTED'}
                    </span>
                  </div>
                </div>
              </Link>
            ))}
          </div>

          {data && data.totalPages > 1 && (
            <div className="pagination">
              <button type="button" className="pagination-btn" disabled={page === 0} onClick={() => setPage(page - 1)}>
                Previous
              </button>
              <span className="pagination-info">Page {page + 1} of {data.totalPages}</span>
              <button type="button" className="pagination-btn" disabled={data.last} onClick={() => setPage(page + 1)}>
                Next
              </button>
            </div>
          )}
        </>
      )}

      <MetadataModal
        resourceType="video"
        resource={inspectVideo}
        onClose={() => setInspectVideo(null)}
      />

      <PublishToSocialsModal
        media={socialMedia}
        onClose={() => setSocialMedia(null)}
      />
    </div>
  );
}
