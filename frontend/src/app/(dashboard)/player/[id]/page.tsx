'use client';

import { useState, useEffect } from 'react';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDate, formatDuration } from '@/lib/utils';
import HlsPlayer from '@/components/media/HlsPlayer';
import type { VideoResponse, TranscodeJobResponse, CollectionResponse } from '@/types';
import { Calendar, HardDrive, Clock, Film, Loader, FolderPlus } from 'lucide-react';

export default function PlayerPage() {
  const params = useParams();
  const id = Number(params.id);
  const [video, setVideo] = useState<VideoResponse | null>(null);
  const [job, setJob] = useState<TranscodeJobResponse | null>(null);
  const [collections, setCollections] = useState<CollectionResponse[]>([]);
  const [selectedCollectionId, setSelectedCollectionId] = useState('');
  const [addingToCollection, setAddingToCollection] = useState(false);
  const [loading, setLoading] = useState(true);
  const [transcoding, setTranscoding] = useState(false);
  const toast = useToast();

  useEffect(() => {
    async function load() {
      try {
        const [v, cols] = await Promise.all([
          api.videos.get(id),
          api.collections.list().catch(() => [] as CollectionResponse[]),
        ]);
        setVideo(v);
        setCollections(cols);
        if (cols.length > 0) {
          setSelectedCollectionId(String(cols[0].id));
        }
        if (v.transcodeStatus) {
          try {
            const j = await api.videos.getTranscodeStatus(id);
            setJob(j);
          } catch {
            // No transcode job yet
          }
        }
      } catch {
        toast.error('Failed to load video');
      } finally {
        setLoading(false);
      }
    }
    load();
  }, [id, toast]);

  useEffect(() => {
    const status = job?.status || video?.transcodeStatus;
    if (status !== 'QUEUED' && status !== 'PROCESSING') return;

    const timer = setInterval(async () => {
      try {
        const latestJob = await api.videos.getTranscodeStatus(id);
        setJob(latestJob);
        if (latestJob.status === 'COMPLETED' || latestJob.status === 'FAILED') {
          const updatedVideo = await api.videos.get(id);
          setVideo(updatedVideo);
          if (latestJob.status === 'COMPLETED') {
            toast.success('HLS transcoding completed');
          } else {
            toast.error(latestJob.errorMessage || 'Transcoding failed');
          }
        }
      } catch {
        // Keep polling on transient errors
      }
    }, 2500);

    return () => clearInterval(timer);
  }, [id, job?.status, video?.transcodeStatus, toast]);

  const handleTranscode = async () => {
    setTranscoding(true);
    try {
      const j = await api.videos.submitTranscode(id);
      setJob(j);
      toast.success('Transcode job submitted');
      const v = await api.videos.get(id);
      setVideo(v);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Transcode failed');
    } finally {
      setTranscoding(false);
    }
  };

  const handleAddToCollection = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedCollectionId) return;
    setAddingToCollection(true);
    try {
      await api.collections.addVideo(Number(selectedCollectionId), id);
      const updated = await api.videos.get(id);
      setVideo(updated);
      toast.success('Video added to collection');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to add to collection');
    } finally {
      setAddingToCollection(false);
    }
  };

  if (loading) {
    return (
      <div className="page-container">
        <div className="page-loading"><div className="spinner" /></div>
      </div>
    );
  }

  if (!video) {
    return (
      <div className="page-container">
        <div className="empty-state">
          <h3>Video not found</h3>
        </div>
      </div>
    );
  }

  const hlsSrc = video.hlsPlaylistUrl || api.videos.hlsUrl(id);
  const hasHls = video.transcodeStatus === 'COMPLETED';

  return (
    <div className="page-container slide-up">
      {/* Player */}
      {hasHls ? (
        <HlsPlayer
          src={hlsSrc}
          poster={video.thumbnailUrl || undefined}
        />
      ) : (
        <div className="player-wrapper">
          <video
            src={api.videos.streamUrl(id)}
            controls
            playsInline
            poster={video.thumbnailUrl || undefined}
            style={{ width: '100%', height: '100%' }}
          />
        </div>
      )}

      {/* Video Info */}
      <div className="player-info">
        <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', gap: 16, flexWrap: 'wrap' }}>
          <div>
            <h1 className="player-title">{video.title}</h1>
            {video.description && <p className="player-description">{video.description}</p>}
          </div>

          {/* Transcode Button */}
          {video.transcodeStatus !== 'COMPLETED' && video.transcodeStatus !== 'PROCESSING' && video.transcodeStatus !== 'QUEUED' && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={handleTranscode}
              disabled={transcoding}
            >
              {transcoding ? <Loader size={16} className="spinner" /> : <Film size={16} />}
              Transcode to HLS
            </button>
          )}
        </div>

        <div className="player-meta" style={{ marginTop: 16 }}>
          <div className="player-meta-item">
            <Calendar size={14} /> {formatDate(video.createdAt)}
          </div>
          <div className="player-meta-item">
            <HardDrive size={14} /> {formatBytes(video.size)}
          </div>
          {video.duration != null && (
            <div className="player-meta-item">
              <Clock size={14} /> {formatDuration(video.duration)}
            </div>
          )}
          {video.collectionName && (
            <span className="badge badge-default">{video.collectionName}</span>
          )}
          {video.transcodeStatus && (
            <span className={`badge badge-${
              video.transcodeStatus === 'COMPLETED' ? 'success'
              : video.transcodeStatus === 'FAILED' ? 'error'
              : video.transcodeStatus === 'PROCESSING' ? 'warning'
              : 'info'
            }`}>
              {video.transcodeStatus}
            </span>
          )}
        </div>

        {collections.length > 0 && (
          <form
            onSubmit={handleAddToCollection}
            style={{ display: 'flex', alignItems: 'flex-end', gap: 12, marginTop: 16, flexWrap: 'wrap' }}
          >
            <div className="input-group" style={{ minWidth: 220 }}>
              <label htmlFor="video-collection">Collection</label>
              <select
                id="video-collection"
                className="input"
                value={selectedCollectionId}
                onChange={(e) => setSelectedCollectionId(e.target.value)}
              >
                {collections.map((c) => (
                  <option key={c.id} value={String(c.id)}>{c.name}</option>
                ))}
              </select>
            </div>
            <button type="submit" className="btn btn-secondary" disabled={addingToCollection}>
              <FolderPlus size={16} /> {addingToCollection ? 'Saving...' : 'Add to Collection'}
            </button>
          </form>
        )}

        {/* Transcode Job Details */}
        {job && (
          <div className="card" style={{ marginTop: 24 }}>
            <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 12 }}>Transcode Job</h3>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12 }}>
              <div>
                <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>Status</div>
                <div style={{ fontSize: 14, fontWeight: 500 }}>{job.status}</div>
              </div>
              {job.renditions && job.renditions.length > 0 && (
                <div>
                  <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>Renditions</div>
                  <div style={{ fontSize: 14, display: 'flex', gap: 4, flexWrap: 'wrap' }}>
                    {job.renditions.map((r) => (
                      <span key={r} className="badge badge-default">{r}</span>
                    ))}
                  </div>
                </div>
              )}
              {job.processingTimeSecs != null && (
                <div>
                  <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>Processing Time</div>
                  <div style={{ fontSize: 14, fontWeight: 500 }}>{formatDuration(job.processingTimeSecs)}</div>
                </div>
              )}
              {job.errorMessage && (
                <div style={{ gridColumn: '1 / -1' }}>
                  <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>Error</div>
                  <div style={{ fontSize: 14, color: 'var(--color-error)' }}>{job.errorMessage}</div>
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
