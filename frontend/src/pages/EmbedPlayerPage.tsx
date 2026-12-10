import { useState, useEffect } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '@/lib/api';
import HlsPlayer from '@/components/media/HlsPlayer';
import type { EmbedVideoResponse } from '@/types';
import { Lock } from 'lucide-react';

export default function EmbedPlayerPage() {
  const { id } = useParams<{ id: string }>();
  const videoId = Number(id);
  const [video, setVideo] = useState<EmbedVideoResponse | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!videoId) return;
    api.embeds.getVideo(videoId)
      .then(setVideo)
      .catch((err) => setError(err instanceof Error ? err.message : 'Unable to load embed'))
      .finally(() => setLoading(false));
  }, [videoId]);

  if (loading) {
    return (
      <div className="embed-player-shell">
        <div className="spinner" />
      </div>
    );
  }

  if (error || !video) {
    return (
      <div className="embed-player-shell">
        <Lock size={36} style={{ opacity: 0.7, marginBottom: 10 }} />
        <h2 style={{ fontSize: 18, fontWeight: 600 }}>Video Unavailable</h2>
        <p style={{ fontSize: 13, opacity: 0.7, marginTop: 4 }}>
          {error || 'This video is private or restricted.'}
        </p>
      </div>
    );
  }

  return (
    <div className="embed-player-shell">
      <div style={{ width: '100%', maxWidth: 1080 }}>
        {video.hlsPlaylistUrl ? (
          <HlsPlayer src={video.hlsPlaylistUrl} poster={video.thumbnailUrl || undefined} />
        ) : (
          <div className="player-wrapper">
            <video
              src={video.streamUrl}
              poster={video.thumbnailUrl || undefined}
              controls
              playsInline
              style={{ width: '100%', height: '100%' }}
            />
          </div>
        )}
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 10, fontSize: 12, opacity: 0.7 }}>
          <span>{video.title}</span>
          <span>Powered by StreamHost</span>
        </div>
      </div>
    </div>
  );
}
