import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '@/lib/auth-context';
import { useOrg } from '@/lib/org-context';
import { api } from '@/lib/api';
import { formatBytes } from '@/lib/utils';
import type { UsageSummary, ImageResponse, VideoResponse } from '@/types';
import ImageTransformModal from '@/components/media/ImageTransformModal';
import { Image as ImageIcon, Video, Zap, ArrowRight } from 'lucide-react';

export default function DashboardPage() {
  const { user } = useAuth();
  const { activeOrg } = useOrg();
  const [usage, setUsage] = useState<UsageSummary | null>(null);
  const [images, setImages] = useState<ImageResponse[]>([]);
  const [videos, setVideos] = useState<VideoResponse[]>([]);
  const [transformImage, setTransformImage] = useState<ImageResponse | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    async function load() {
      try {
        const [usageData, imgData, vidData] = await Promise.all([
          api.plans.current(),
          api.images.list(0, 5),
          api.videos.list(0, 5),
        ]);
        setUsage(usageData);
        setImages(imgData.content);
        setVideos(vidData.content);
      } catch (err) {
        console.error('Failed to load dashboard:', err);
      } finally {
        setLoading(false);
      }
    }
    load();
  }, []);

  if (loading) {
    return (
      <div className="page-container">
        <div className="page-loading"><div className="spinner" /></div>
      </div>
    );
  }

  const quotaPercent = (q: { used: number; limit: number }) =>
    q.limit > 0 ? Math.min(100, Math.round((q.used / q.limit) * 100)) : 0;

  const quotaLevel = (pct: number) =>
    pct >= 90 ? 'danger' : pct >= 70 ? 'warning' : 'safe';

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Welcome back, {user?.name || 'there'} 👋</h1>
          <p className="subtitle">
            Workspace:{' '}
            <span className="badge badge-accent">
              {activeOrg ? `${activeOrg.name} (${activeOrg.myRole})` : 'Personal Vault'}
            </span>
          </p>
        </div>
        <Link to="/upload" className="btn btn-primary">
          <Zap size={16} /> Upload Media
        </Link>
      </div>

      <div className="stats-grid" style={{ marginBottom: 32 }}>
        <div className="card stat-card">
          <div className="stat-card-label">Plan</div>
          <div className="stat-card-value">
            <span className="badge badge-accent">{usage?.plan || user?.plan}</span>
          </div>
          <Link to="/plans" className="stat-card-sub" style={{ color: 'var(--accent-mid)' }}>
            Manage plan →
          </Link>
        </div>
        <div className="card stat-card">
          <div className="stat-card-label">Storage Used</div>
          <div className="stat-card-value">{usage ? formatBytes(usage.storage.used) : '—'}</div>
          <div className="stat-card-sub">
            of {usage ? (usage.storage.limit < 0 ? '∞' : formatBytes(usage.storage.limit)) : '—'}
          </div>
          {usage && usage.storage.limit > 0 && (
            <div className="quota-bar" style={{ marginTop: 8 }}>
              <div
                className={`quota-bar-fill ${quotaLevel(quotaPercent(usage.storage))}`}
                style={{ width: `${quotaPercent(usage.storage)}%` }}
              />
            </div>
          )}
        </div>
        <div className="card stat-card">
          <div className="stat-card-label">Bandwidth</div>
          <div className="stat-card-value">{usage ? formatBytes(usage.bandwidth.used) : '—'}</div>
          <div className="stat-card-sub">
            of {usage ? (usage.bandwidth.limit < 0 ? '∞' : formatBytes(usage.bandwidth.limit)) : '—'} / month
          </div>
        </div>
        <div className="card stat-card">
          <div className="stat-card-label">Transforms</div>
          <div className="stat-card-value">{usage ? usage.transforms.used.toLocaleString() : '—'}</div>
          <div className="stat-card-sub">
            of {usage ? (usage.transforms.limit < 0 ? '∞' : usage.transforms.limit.toLocaleString()) : '—'} / month
          </div>
        </div>
      </div>

      <div style={{ marginBottom: 32 }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 16 }}>
          <h2 style={{ fontSize: 18, fontWeight: 600, display: 'flex', alignItems: 'center', gap: 8 }}>
            <ImageIcon size={20} /> Recent Images
          </h2>
          <Link to="/images" className="btn btn-ghost btn-sm">
            View all <ArrowRight size={14} />
          </Link>
        </div>
        {images.length === 0 ? (
          <div className="card" style={{ textAlign: 'center', padding: 40, color: 'var(--color-text-tertiary)' }}>
            No images uploaded yet
          </div>
        ) : (
          <div className="media-grid">
            {images.map((img) => (
              <div
                key={img.id}
                className="media-card"
                role="button"
                tabIndex={0}
                style={{ cursor: 'pointer' }}
                onClick={() => setTransformImage(img)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setTransformImage(img);
                  }
                }}
              >
                <div className="media-card-thumb">
                  <img src={api.images.viewUrl(img.id, { w: 400, h: 250 })} alt={img.name} loading="lazy" />
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{img.name}</div>
                  <div className="media-card-meta">
                    <span>{formatBytes(img.size)}</span>
                    <span>{img.contentType}</span>
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      <div>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 16 }}>
          <h2 style={{ fontSize: 18, fontWeight: 600, display: 'flex', alignItems: 'center', gap: 8 }}>
            <Video size={20} /> Recent Videos
          </h2>
          <Link to="/videos" className="btn btn-ghost btn-sm">
            View all <ArrowRight size={14} />
          </Link>
        </div>
        {videos.length === 0 ? (
          <div className="card" style={{ textAlign: 'center', padding: 40, color: 'var(--color-text-tertiary)' }}>
            No videos uploaded yet
          </div>
        ) : (
          <div className="media-grid">
            {videos.map((vid) => (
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
                  {vid.duration && (
                    <div className="media-card-duration">
                      {Math.floor(vid.duration / 60)}:{String(Math.floor(vid.duration % 60)).padStart(2, '0')}
                    </div>
                  )}
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{vid.title}</div>
                  <div className="media-card-meta">
                    <span>{formatBytes(vid.size)}</span>
                    {vid.transcodeStatus && (
                      <span className={`badge badge-${vid.transcodeStatus === 'COMPLETED' ? 'success' : vid.transcodeStatus === 'FAILED' ? 'error' : 'warning'}`}>
                        {vid.transcodeStatus}
                      </span>
                    )}
                  </div>
                </div>
              </Link>
            ))}
          </div>
        )}
      </div>

      <ImageTransformModal
        key={transformImage?.id ?? 'closed'}
        image={transformImage}
        onClose={() => setTransformImage(null)}
        onUpdated={(updated) => {
          setTransformImage(updated);
          setImages((prev) => prev.map((it) => (it.id === updated.id ? updated : it)));
        }}
      />
    </div>
  );
}
