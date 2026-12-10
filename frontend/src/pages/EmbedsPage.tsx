import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import type { VideoResponse, Visibility } from '@/types';
import { Code2, Copy, ExternalLink, Shield, Video, Search } from 'lucide-react';

export default function EmbedsPage() {
  const [videos, setVideos] = useState<VideoResponse[]>([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [savingId, setSavingId] = useState<number | null>(null);
  const [drafts, setDrafts] = useState<Record<number, { visibility: Visibility; allowedEmbedDomains: string }>>({});
  const toast = useToast();

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const req = search.trim() ? api.videos.search(search.trim(), 0, 50) : api.videos.list(0, 50);
    req
      .then((res) => {
        if (cancelled) return;
        setVideos(res.content);
        const nextDrafts: Record<number, { visibility: Visibility; allowedEmbedDomains: string }> = {};
        res.content.forEach((v) => {
          nextDrafts[v.id] = {
            visibility: v.visibility || 'UNLISTED',
            allowedEmbedDomains: v.allowedEmbedDomains || '',
          };
        });
        setDrafts(nextDrafts);
      })
      .catch(() => {
        if (!cancelled) toast.error('Failed to load videos for embed hub');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => { cancelled = true; };
  }, [search, toast]);

  const copyText = (text: string, label: string) => {
    navigator.clipboard.writeText(text)
      .then(() => toast.success(`${label} copied`))
      .catch(() => toast.error('Could not copy'));
  };

  const handleSave = async (videoId: number) => {
    const draft = drafts[videoId];
    if (!draft) return;
    setSavingId(videoId);
    try {
      const updated = await api.videos.updateSettings(videoId, draft);
      setVideos((prev) => prev.map((v) => (v.id === videoId ? updated : v)));
      toast.success('Embed permissions updated');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to update settings');
    } finally {
      setSavingId(null);
    }
  };

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Embeds &amp; Delivery Hub</h1>
          <p className="subtitle">
            Generate iframe players, HLS/DASH URLs, and manage visibility &amp; domain allowlists
          </p>
        </div>
        <form onSubmit={(e) => e.preventDefault()} className="search-bar">
          <Search size={16} />
          <input
            type="search"
            placeholder="Search embed videos..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </form>
      </div>

      {loading ? (
        <div className="page-loading"><div className="spinner" /></div>
      ) : videos.length === 0 ? (
        <div className="empty-state">
          <Code2 size={48} />
          <h3>{search.trim() ? 'No matching videos' : 'No videos in this workspace'}</h3>
          <p>{search.trim() ? 'Try a different video title' : 'Upload a video first to generate iframe embeds and HLS/DASH delivery links'}</p>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          {videos.map((v) => {
            const draft = drafts[v.id] || { visibility: v.visibility || 'UNLISTED', allowedEmbedDomains: v.allowedEmbedDomains || '' };
            const embedUrl = `${window.location.origin}/embed/${v.id}`;
            const iframeSnippet = `<iframe src="${embedUrl}" width="100%" height="450" style="border:0;border-radius:12px;" allowfullscreen></iframe>`;
            return (
              <div key={v.id} className="card">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 12, flexWrap: 'wrap', marginBottom: 12 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                    <div style={{
                      width: 64, height: 40, borderRadius: 'var(--radius-sm)', overflow: 'hidden',
                      background: 'var(--bg-tertiary)', display: 'flex', alignItems: 'center', justifyContent: 'center',
                    }}>
                      {v.thumbnailUrl ? (
                        <img src={v.thumbnailUrl} alt={v.title} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                      ) : (
                        <Video size={18} style={{ color: 'var(--color-text-tertiary)' }} />
                      )}
                    </div>
                    <div>
                      <div style={{ fontWeight: 600, fontSize: 15 }}>{v.title}</div>
                      <div style={{ display: 'flex', gap: 6, marginTop: 4, flexWrap: 'wrap' }}>
                        <span className={`badge ${v.visibility === 'PRIVATE' ? 'badge-warning' : v.visibility === 'PUBLIC' ? 'badge-success' : 'badge-info'}`}>
                          {v.visibility || 'UNLISTED'}
                        </span>
                        {v.transcodeStatus === 'COMPLETED' && (
                          <span className="badge badge-success">HLS + DASH Ready</span>
                        )}
                      </div>
                    </div>
                  </div>

                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    <a href={embedUrl} target="_blank" rel="noopener noreferrer" className="btn btn-secondary btn-sm">
                      <ExternalLink size={14} /> Preview Embed
                    </a>
                    <Link to={`/player/${v.id}`} className="btn btn-secondary btn-sm">
                      Open Studio Player
                    </Link>
                    <button type="button" className="btn btn-primary btn-sm" onClick={() => copyText(iframeSnippet, 'Iframe snippet')}>
                      <Copy size={14} /> Copy Iframe
                    </button>
                  </div>
                </div>

                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 10, alignItems: 'end', marginBottom: 12 }}>
                  <div className="input-group">
                    <label htmlFor={`emb-vis-${v.id}`}>Visibility</label>
                    <select
                      id={`emb-vis-${v.id}`}
                      className="input"
                      value={draft.visibility}
                      onChange={(e) => setDrafts((prev) => ({ ...prev, [v.id]: { ...draft, visibility: e.target.value as Visibility } }))}
                    >
                      <option value="UNLISTED">UNLISTED</option>
                      <option value="PUBLIC">PUBLIC</option>
                      <option value="PRIVATE">PRIVATE</option>
                    </select>
                  </div>
                  <div className="input-group">
                    <label htmlFor={`emb-dom-${v.id}`}>Allowed Embed Domains (CSV)</label>
                    <input
                      id={`emb-dom-${v.id}`}
                      className="input"
                      placeholder="Blank = embeddable everywhere"
                      value={draft.allowedEmbedDomains}
                      onChange={(e) => setDrafts((prev) => ({ ...prev, [v.id]: { ...draft, allowedEmbedDomains: e.target.value } }))}
                    />
                  </div>
                  <button
                    type="button"
                    className="btn btn-secondary"
                    onClick={() => handleSave(v.id)}
                    disabled={savingId === v.id}
                  >
                    <Shield size={14} /> {savingId === v.id ? 'Saving...' : 'Save Access Rules'}
                  </button>
                </div>

                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => copyText(v.link, 'MP4 Stream URL')}>
                    <Copy size={13} /> Copy Stream URL
                  </button>
                  {v.hlsPlaylistUrl && (
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => copyText(v.hlsPlaylistUrl!, 'HLS Playlist URL')}>
                      <Copy size={13} /> Copy HLS (.m3u8)
                    </button>
                  )}
                  {v.dashManifestUrl && (
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => copyText(v.dashManifestUrl!, 'DASH Manifest URL')}>
                      <Copy size={13} /> Copy DASH (.mpd)
                    </button>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
