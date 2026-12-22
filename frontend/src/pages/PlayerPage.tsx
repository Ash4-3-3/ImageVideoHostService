import { useState, useEffect } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDate, formatDuration } from '@/lib/utils';
import HlsPlayer from '@/components/media/HlsPlayer';
import ResourceMetadataPanel from '@/components/media/ResourceMetadataPanel';
import PublishToSocialsModal from '@/components/social/PublishToSocialsModal';
import type { MediaSelection } from '@/components/social/SocialPublishComposer';
import type { VideoResponse, TranscodeJobResponse, CollectionResponse, Visibility } from '@/types';
import { Calendar, HardDrive, Clock, Film, Loader, FolderPlus, RefreshCw, Shield, Code2, Copy, Share2 } from 'lucide-react';

export default function PlayerPage() {
  const params = useParams<{ id: string }>();
  const id = Number(params.id);
  const [video, setVideo] = useState<VideoResponse | null>(null);
  const [job, setJob] = useState<TranscodeJobResponse | null>(null);
  const [socialMedia, setSocialMedia] = useState<MediaSelection | null>(null);
  const [collections, setCollections] = useState<CollectionResponse[]>([]);
  const [selectedCollectionId, setSelectedCollectionId] = useState('');
  const [addingToCollection, setAddingToCollection] = useState(false);
  const [loading, setLoading] = useState(true);
  const [transcoding, setTranscoding] = useState(false);
  const [visibility, setVisibility] = useState<Visibility>('UNLISTED');
  const [allowedDomains, setAllowedDomains] = useState('');
  const [savingSettings, setSavingSettings] = useState(false);
  const toast = useToast();

  useEffect(() => {
    async function load() {
      try {
        const [v, cols] = await Promise.all([
          api.videos.get(id),
          api.collections.list().catch(() => [] as CollectionResponse[]),
        ]);
        setVideo(v);
        setVisibility(v.visibility || 'UNLISTED');
        setAllowedDomains(v.allowedEmbedDomains || '');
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
    if (
      video?.transcodeStatus === 'COMPLETED' &&
      !confirm('Re-run transcoding for this video? This will regenerate HLS and DASH outputs and count toward your monthly transcode quota.')
    ) {
      return;
    }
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

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSettings(true);
    try {
      const updated = await api.videos.updateSettings(id, {
        visibility,
        allowedEmbedDomains: allowedDomains,
      });
      setVideo(updated);
      toast.success('Video visibility & embed settings updated');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to update settings');
    } finally {
      setSavingSettings(false);
    }
  };

  const copyText = async (text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      toast.success(`${label} copied`);
    } catch {
      toast.error('Could not copy');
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

      <div className="player-info">
        <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', gap: 16, flexWrap: 'wrap' }}>
          <div>
            <h1 className="player-title">{video.title}</h1>
            {video.description && <p className="player-description">{video.description}</p>}
          </div>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setSocialMedia({ type: 'VIDEO', id: video.id, title: video.title })}
            >
              <Share2 size={16} /> Publish to Socials
            </button>
            {video.transcodeStatus === 'PROCESSING' || video.transcodeStatus === 'QUEUED' ? (
              <button type="button" className="btn btn-secondary" disabled>
                <Loader size={16} className="spinner" />
                Transcoding...
              </button>
            ) : (
              <button
                type="button"
                className={`btn ${video.transcodeStatus === 'COMPLETED' ? 'btn-secondary' : 'btn-primary'}`}
                onClick={handleTranscode}
                disabled={transcoding}
              >
                {transcoding ? (
                  <Loader size={16} className="spinner" />
                ) : video.transcodeStatus === 'COMPLETED' ? (
                  <RefreshCw size={16} />
                ) : (
                  <Film size={16} />
                )}
                {video.transcodeStatus === 'COMPLETED'
                  ? 'Re-transcode'
                  : video.transcodeStatus === 'FAILED'
                    ? 'Retry Transcode'
                    : 'Transcode (HLS + DASH)'}
              </button>
            )}
          </div>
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

        <div className="card" style={{ marginTop: 24 }}>
          <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14 }}>Metadata &amp; Links</h3>
          <ResourceMetadataPanel resourceType="video" resource={video} />
        </div>

        <div className="card" style={{ marginTop: 24 }}>
          <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14, display: 'flex', alignItems: 'center', gap: 8 }}>
            <Shield size={16} /> Visibility &amp; Embed Controls
          </h3>
          <form onSubmit={handleSaveSettings} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12, alignItems: 'end' }}>
            <div className="input-group">
              <label htmlFor="vid-visibility">Visibility</label>
              <select
                id="vid-visibility"
                className="input"
                value={visibility}
                onChange={(e) => setVisibility(e.target.value as Visibility)}
              >
                <option value="UNLISTED">UNLISTED (Shareable by link / embed)</option>
                <option value="PUBLIC">PUBLIC</option>
                <option value="PRIVATE">PRIVATE (Owner / Org members only)</option>
              </select>
            </div>
            <div className="input-group">
              <label htmlFor="vid-domains">Allowed Embed Domains (optional CSV)</label>
              <input
                id="vid-domains"
                className="input"
                placeholder="https://site.com, *.app.io"
                value={allowedDomains}
                onChange={(e) => setAllowedDomains(e.target.value)}
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={savingSettings}>
              {savingSettings ? 'Saving...' : 'Save Visibility & Domains'}
            </button>
          </form>

          <div style={{ marginTop: 18, borderTop: '1px solid var(--border-subtle)', paddingTop: 16 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 8 }}>
              <span style={{ fontSize: 13, fontWeight: 600, display: 'flex', alignItems: 'center', gap: 6 }}>
                <Code2 size={14} /> Responsive Iframe Embed Code
              </span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => copyText(
                  `<iframe src="${window.location.origin}/embed/${video.id}" width="100%" height="450" style="border:0;border-radius:12px;" allowfullscreen></iframe>`,
                  'Embed snippet'
                )}
              >
                <Copy size={13} /> Copy Iframe
              </button>
            </div>
            <pre className="code-block">
              {`<iframe src="${window.location.origin}/embed/${video.id}" width="100%" height="450" style="border:0;border-radius:12px;" allowfullscreen></iframe>`}
            </pre>
          </div>
        </div>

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
      <PublishToSocialsModal
        media={socialMedia}
        onClose={() => setSocialMedia(null)}
      />
    </div>
  );
}
