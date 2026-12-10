import { useState, useEffect } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDate } from '@/lib/utils';
import MetadataModal from '@/components/media/MetadataModal';
import type { CollectionResponse, ImageResponse, VideoResponse } from '@/types';
import { Image as ImageIcon, Video, ArrowLeft, Trash2, Info, Share2, Copy, ExternalLink, Lock } from 'lucide-react';

export default function CollectionDetailPage() {
  const params = useParams<{ id: string }>();
  const id = Number(params.id);
  const [collection, setCollection] = useState<CollectionResponse | null>(null);
  const [images, setImages] = useState<ImageResponse[]>([]);
  const [videos, setVideos] = useState<VideoResponse[]>([]);
  const [inspectItem, setInspectItem] = useState<{ type: 'image' | 'video'; item: ImageResponse | VideoResponse } | null>(null);
  const [loading, setLoading] = useState(true);
  const [tab, setTab] = useState<'images' | 'videos'>('images');
  const [togglingShare, setTogglingShare] = useState(false);
  const toast = useToast();

  useEffect(() => {
    async function load() {
      try {
        const [col, imgs, vids] = await Promise.all([
          api.collections.get(id),
          api.collections.getImages(id),
          api.collections.getVideos(id),
        ]);
        setCollection(col);
        setImages(imgs);
        setVideos(vids);
      } catch {
        toast.error('Failed to load collection');
      } finally {
        setLoading(false);
      }
    }
    load();
  }, [id, toast]);

  const handleRemoveImage = async (imageId: number) => {
    try {
      await api.collections.removeImage(id, imageId);
      setImages((prev) => prev.filter((i) => i.id !== imageId));
      toast.success('Image removed from collection');
    } catch {
      toast.error('Failed to remove image');
    }
  };

  const handleRemoveVideo = async (videoId: number) => {
    try {
      await api.collections.removeVideo(id, videoId);
      setVideos((prev) => prev.filter((v) => v.id !== videoId));
      toast.success('Video removed from collection');
    } catch {
      toast.error('Failed to remove video');
    }
  };

  const handleToggleShare = async () => {
    if (!collection) return;
    setTogglingShare(true);
    try {
      const updated = await api.collections.toggleShare(id, !collection.isPublic);
      setCollection(updated);
      toast.success(updated.isPublic ? 'Public share link enabled' : 'Collection is now private');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to update share settings');
    } finally {
      setTogglingShare(false);
    }
  };

  const shareUrl = collection?.shareToken
    ? `${window.location.origin}/share/collection/${collection.shareToken}`
    : '';

  if (loading) {
    return (
      <div className="page-container">
        <div className="page-loading"><div className="spinner" /></div>
      </div>
    );
  }

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <Link to="/collections" className="btn btn-ghost btn-icon">
            <ArrowLeft size={18} />
          </Link>
          <div>
            <h1>{collection?.name || 'Collection'}</h1>
            <p className="subtitle">
              {collection?.description ? `${collection.description} · ` : ''}
              {images.length} images, {videos.length} videos
              {collection?.createdAt ? ` · Created ${formatDate(collection.createdAt)}` : ''}
            </p>
          </div>
        </div>
        {collection && (
          <button
            type="button"
            className={`btn btn-sm ${collection.isPublic ? 'btn-secondary' : 'btn-primary'}`}
            onClick={handleToggleShare}
            disabled={togglingShare}
          >
            {collection.isPublic ? <Lock size={14} /> : <Share2 size={14} />}
            {collection.isPublic ? 'Disable Public Share' : 'Enable Public Share'}
          </button>
        )}
      </div>

      {collection?.isPublic && shareUrl && (
        <div className="card" style={{ marginBottom: 20, display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
          <span className="badge badge-success">Public Gallery Active</span>
          <input className="input" value={shareUrl} readOnly style={{ flex: 1, minWidth: 240, fontSize: 13 }} />
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => {
              navigator.clipboard.writeText(shareUrl);
              toast.success('Share link copied');
            }}
          >
            <Copy size={14} /> Copy Link
          </button>
          <a href={shareUrl} target="_blank" rel="noopener noreferrer" className="btn btn-secondary btn-sm">
            <ExternalLink size={14} /> Open Gallery
          </a>
        </div>
      )}

      <div style={{ display: 'flex', gap: 4, marginBottom: 24 }}>
        <button
          type="button"
          className={`btn btn-sm ${tab === 'images' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setTab('images')}
        >
          <ImageIcon size={14} /> Images ({images.length})
        </button>
        <button
          type="button"
          className={`btn btn-sm ${tab === 'videos' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setTab('videos')}
        >
          <Video size={14} /> Videos ({videos.length})
        </button>
      </div>

      {tab === 'images' && (
        images.length === 0 ? (
          <div className="empty-state">
            <ImageIcon size={48} />
            <h3>No images in this collection</h3>
          </div>
        ) : (
          <div className="media-grid">
            {images.map((img) => (
              <div key={img.id} className="media-card">
                <div className="media-card-thumb">
                  <img src={api.images.viewUrl(img.id, { w: 400, h: 250 })} alt={img.name} loading="lazy" />
                </div>
                <div className="media-card-actions">
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="View metadata"
                    onClick={() => setInspectItem({ type: 'image', item: img })}
                  >
                    <Info />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Remove from collection"
                    onClick={() => handleRemoveImage(img.id)}
                  >
                    <Trash2 />
                  </button>
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{img.name}</div>
                  <div className="media-card-meta">
                    <span>{formatBytes(img.size)}</span>
                  </div>
                </div>
              </div>
            ))}
          </div>
        )
      )}

      {tab === 'videos' && (
        videos.length === 0 ? (
          <div className="empty-state">
            <Video size={48} />
            <h3>No videos in this collection</h3>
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
                </div>
                <div className="media-card-actions">
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="View metadata"
                    onClick={(e) => {
                      e.preventDefault();
                      setInspectItem({ type: 'video', item: vid });
                    }}
                  >
                    <Info />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Remove from collection"
                    onClick={(e) => { e.preventDefault(); handleRemoveVideo(vid.id); }}
                  >
                    <Trash2 />
                  </button>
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
        )
      )}

      <MetadataModal
        resourceType={inspectItem?.type ?? 'image'}
        resource={inspectItem?.item ?? null}
        onClose={() => setInspectItem(null)}
      />
    </div>
  );
}
