import { useState, useEffect } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '@/lib/api';
import { formatBytes, formatDuration } from '@/lib/utils';
import type { SharedCollectionResponse } from '@/types';
import { FolderOpen, Image as ImageIcon, Video, Lock } from 'lucide-react';

export default function SharedCollectionPage() {
  const { token } = useParams<{ token: string }>();
  const [collection, setCollection] = useState<SharedCollectionResponse | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!token) return;
    api.publicCollections.get(token)
      .then(setCollection)
      .catch((err) => setError(err instanceof Error ? err.message : 'Collection not found'))
      .finally(() => setLoading(false));
  }, [token]);

  if (loading) {
    return (
      <div className="page-container">
        <div className="page-loading"><div className="spinner" /></div>
      </div>
    );
  }

  if (error || !collection) {
    return (
      <div className="page-container">
        <div className="empty-state">
          <Lock size={44} />
          <h3>Shared collection unavailable</h3>
          <p>{error || 'This link may have been disabled by its owner.'}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="page-container slide-up" style={{ maxWidth: 1120, margin: '0 auto' }}>
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
          <div style={{
            width: 48, height: 48, borderRadius: 'var(--radius-md)',
            background: 'var(--gradient-accent)', display: 'flex', alignItems: 'center', justifyContent: 'center',
          }}>
            <FolderOpen size={24} color="#fff" />
          </div>
          <div>
            <h1>{collection.name}</h1>
            <p className="subtitle">
              {collection.description ? `${collection.description} · ` : ''}
              {collection.organizationName || collection.ownerName || 'StreamHost'} · {collection.images.length} images, {collection.videos.length} videos
            </p>
          </div>
        </div>
      </div>

      {collection.images.length > 0 && (
        <section style={{ marginBottom: 32 }}>
          <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14, display: 'flex', alignItems: 'center', gap: 8 }}>
            <ImageIcon size={16} /> Images ({collection.images.length})
          </h2>
          <div className="media-grid">
            {collection.images.map((img) => (
              <a
                key={img.id}
                href={api.images.viewUrl(img.id)}
                target="_blank"
                rel="noopener noreferrer"
                className="media-card"
              >
                <div className="media-card-thumb">
                  <img src={api.images.viewUrl(img.id, { w: 480, h: 300 })} alt={img.name} loading="lazy" />
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{img.name}</div>
                  <div className="media-card-meta">
                    <span>{formatBytes(img.size)}{img.width && img.height ? ` · ${img.width}×${img.height}` : ''}</span>
                  </div>
                </div>
              </a>
            ))}
          </div>
        </section>
      )}

      {collection.videos.length > 0 && (
        <section>
          <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14, display: 'flex', alignItems: 'center', gap: 8 }}>
            <Video size={16} /> Videos ({collection.videos.length})
          </h2>
          <div className="media-grid">
            {collection.videos.map((vid) => (
              <Link key={vid.id} to={`/embed/${vid.id}`} className="media-card">
                <div className="media-card-thumb">
                  {vid.thumbnailUrl ? (
                    <img src={vid.thumbnailUrl} alt={vid.title} loading="lazy" />
                  ) : (
                    <div style={{ width: '100%', height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--color-text-tertiary)' }}>
                      <Video size={32} />
                    </div>
                  )}
                  {vid.duration != null && (
                    <div className="media-card-duration">{formatDuration(vid.duration)}</div>
                  )}
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{vid.title}</div>
                  <div className="media-card-meta">
                    <span>{formatBytes(vid.size)}</span>
                  </div>
                </div>
              </Link>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
