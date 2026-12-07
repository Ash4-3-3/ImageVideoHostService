'use client';

import { useState, useEffect } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes } from '@/lib/utils';
import type { ImageResponse, VideoResponse } from '@/types';
import { Image as ImageIcon, Video, ArrowLeft, Trash2 } from 'lucide-react';

export default function CollectionDetailPage() {
  const params = useParams();
  const id = Number(params.id);
  const [images, setImages] = useState<ImageResponse[]>([]);
  const [videos, setVideos] = useState<VideoResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [tab, setTab] = useState<'images' | 'videos'>('images');
  const toast = useToast();

  useEffect(() => {
    async function load() {
      try {
        const [imgs, vids] = await Promise.all([
          api.collections.getImages(id),
          api.collections.getVideos(id),
        ]);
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
          <Link href="/collections" className="btn btn-ghost btn-icon">
            <ArrowLeft size={18} />
          </Link>
          <div>
            <h1>Collection</h1>
            <p className="subtitle">{images.length} images, {videos.length} videos</p>
          </div>
        </div>
      </div>

      {/* Tabs */}
      <div style={{ display: 'flex', gap: 4, marginBottom: 24 }}>
        <button
          className={`btn btn-sm ${tab === 'images' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setTab('images')}
        >
          <ImageIcon size={14} /> Images ({images.length})
        </button>
        <button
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
              <Link key={vid.id} href={`/player/${vid.id}`} className="media-card">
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
    </div>
  );
}
