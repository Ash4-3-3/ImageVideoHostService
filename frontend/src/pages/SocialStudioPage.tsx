import { useCallback, useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatDateTime } from '@/lib/utils';
import SocialPublishComposer from '@/components/social/SocialPublishComposer';
import type {
  SocialAccountResponse,
  SocialConfigResponse,
  SocialPlatform,
  SocialPostResponse,
} from '@/types';
import { Share2, Link2, Unlink, RefreshCw, ExternalLink, CheckCircle2, AlertCircle, Clock } from 'lucide-react';

const PLATFORMS: { id: SocialPlatform; label: string; hint: string }[] = [
  { id: 'YOUTUBE', label: 'YouTube', hint: 'Shorts & Videos' },
  { id: 'INSTAGRAM', label: 'Instagram', hint: 'Reels & Photos' },
  { id: 'TIKTOK', label: 'TikTok', hint: 'Vertical Video' },
  { id: 'X', label: 'X (Twitter)', hint: 'Video & Image Posts' },
];

export default function SocialStudioPage() {
  const [config, setConfig] = useState<SocialConfigResponse | null>(null);
  const [accounts, setAccounts] = useState<SocialAccountResponse[]>([]);
  const [posts, setPosts] = useState<SocialPostResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [connecting, setConnecting] = useState<SocialPlatform | null>(null);
  const [retryingId, setRetryingId] = useState<number | null>(null);
  const toast = useToast();

  const loadAll = useCallback(async () => {
    try {
      const [cfg, accs, postPage] = await Promise.all([
        api.social.config(),
        api.social.accounts(),
        api.social.posts(0, 20),
      ]);
      setConfig(cfg);
      setAccounts(accs);
      setPosts(postPage.content);
    } catch {
      toast.error('Failed to load Social Studio');
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const hasActiveJobs = posts.some((p) =>
    p.targets.some((t) => t.status === 'QUEUED' || t.status === 'PREPARING' || t.status === 'PUBLISHING')
  );

  useEffect(() => {
    if (!hasActiveJobs) return;
    const timer = setInterval(() => {
      api.social.posts(0, 20)
        .then((res) => setPosts(res.content))
        .catch(() => {});
    }, 2500);
    return () => clearInterval(timer);
  }, [hasActiveJobs]);

  const handleConnect = async (platform: SocialPlatform) => {
    setConnecting(platform);
    try {
      const res = await api.social.connect(platform);
      if (res.sandboxConnected) {
        toast.success(`${platform} connected (Sandbox mode)`);
        await loadAll();
      } else if (res.authorizationUrl) {
        window.location.href = res.authorizationUrl;
      }
    } catch (err) {
      toast.error(err instanceof Error ? err.message : `Failed to connect ${platform}`);
    } finally {
      setConnecting(null);
    }
  };

  const handleDisconnect = async (accountId: number) => {
    if (!confirm('Disconnect this social account?')) return;
    try {
      await api.social.disconnect(accountId);
      toast.success('Account disconnected');
      await loadAll();
    } catch {
      toast.error('Failed to disconnect account');
    }
  };

  const handleRetry = async (postId: number, targetId: number) => {
    setRetryingId(targetId);
    try {
      const updated = await api.social.retryTarget(postId, targetId);
      setPosts((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
      toast.success('Retry queued');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Retry failed');
    } finally {
      setRetryingId(null);
    }
  };

  const statusBadge = (status: string) => {
    const cls = status === 'PUBLISHED'
      ? 'success'
      : status === 'FAILED'
      ? 'error'
      : status === 'PUBLISHING' || status === 'PREPARING'
      ? 'warning'
      : 'info';
    return <span className={`badge badge-${cls}`}>{status}</span>;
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
        <div>
          <h1 style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Share2 size={26} /> Social Studio
          </h1>
          <p className="subtitle">
            Connect social channels and publish Reels, Shorts, TikToks, and photos in one click
          </p>
        </div>
        {config && (
          <span className={`badge ${config.mockMode ? 'badge-info' : 'badge-success'}`}>
            {config.mockMode ? 'Sandbox Mode Enabled' : 'Live OAuth Mode'}
          </span>
        )}
      </div>

      {/* Connected Accounts */}
      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14 }}>Connected Channels</h2>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12 }}>
          {PLATFORMS.map((p) => {
            const connected = accounts.filter((a) => a.platform === p.id);
            return (
              <div
                key={p.id}
                style={{
                  border: '1px solid var(--border-subtle)',
                  borderRadius: 'var(--radius-md)',
                  padding: 14,
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 10,
                  justifyContent: 'space-between',
                }}
              >
                <div>
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 4 }}>
                    <strong style={{ fontSize: 15 }}>{p.label}</strong>
                    <span className="badge badge-default" style={{ fontSize: 11 }}>{p.hint}</span>
                  </div>
                  {connected.length === 0 ? (
                    <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>Not connected</div>
                  ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginTop: 8 }}>
                      {connected.map((acc) => (
                        <div
                          key={acc.id}
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            gap: 8,
                            fontSize: 13,
                          }}
                        >
                          <span style={{ fontWeight: 500 }}>
                            {acc.accountHandle}
                            {acc.sandbox && (
                              <span className="badge badge-info" style={{ marginLeft: 6, fontSize: 10 }}>
                                Sandbox
                              </span>
                            )}
                          </span>
                          <button
                            type="button"
                            className="btn btn-ghost btn-sm btn-icon"
                            title="Disconnect"
                            onClick={() => handleDisconnect(acc.id)}
                          >
                            <Unlink size={14} />
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={connecting === p.id}
                  onClick={() => handleConnect(p.id)}
                >
                  {connecting === p.id ? <span className="spinner" /> : <><Link2 size={14} /> Connect {p.label}</>}
                </button>
              </div>
            );
          })}
        </div>
      </div>

      {/* 1-Click Composer */}
      <div className="card" style={{ marginBottom: 24 }}>
        <h2 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14 }}>1-Click Cross-Post Composer</h2>
        <SocialPublishComposer
          accounts={accounts}
          onPublished={(post) => setPosts((prev) => [post, ...prev])}
        />
      </div>

      {/* Publish History */}
      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 14 }}>
          <h2 style={{ fontSize: 16, fontWeight: 600 }}>Publish Activity</h2>
          <button type="button" className="btn btn-ghost btn-sm" onClick={loadAll}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>

        {posts.length === 0 ? (
          <div className="empty-state" style={{ padding: 32 }}>
            <Clock size={36} />
            <h3>No social posts yet</h3>
            <p>Select a video or photo above to publish across your connected channels</p>
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
            {posts.map((post) => (
              <div
                key={post.id}
                style={{
                  border: '1px solid var(--border-subtle)',
                  borderRadius: 'var(--radius-md)',
                  padding: 16,
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap', marginBottom: 10 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                    <span className="badge badge-accent">{post.mediaType}</span>
                    <strong>{post.mediaTitle || `Media #${post.mediaId}`}</strong>
                    {post.verticalFormat9x16 && (
                      <span className="badge badge-info">9:16 ({post.verticalCropMode})</span>
                    )}
                  </div>
                  <span style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>
                    {formatDateTime(post.createdAt)}
                  </span>
                </div>

                {post.caption && (
                  <p style={{ fontSize: 13, color: 'var(--color-text-secondary)', marginBottom: 10 }}>
                    {post.caption} {post.hashtags}
                  </p>
                )}

                <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                  {post.targets.map((t) => (
                    <div
                      key={t.id}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 12,
                        flexWrap: 'wrap',
                        padding: '8px 12px',
                        background: 'var(--bg-tertiary)',
                        borderRadius: 'var(--radius-sm)',
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                        {t.status === 'PUBLISHED' ? (
                          <CheckCircle2 size={15} style={{ color: 'var(--color-success)' }} />
                        ) : t.status === 'FAILED' ? (
                          <AlertCircle size={15} style={{ color: 'var(--color-error)' }} />
                        ) : (
                          <Clock size={15} style={{ color: 'var(--color-warning)' }} />
                        )}
                        <span className="badge badge-default">{t.platform}</span>
                        <span style={{ fontSize: 13, fontWeight: 500 }}>{t.accountHandle}</span>
                        <span className="badge badge-default" style={{ fontSize: 11 }}>{t.postFormat}</span>
                        {statusBadge(t.status)}
                      </div>

                      <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                        {t.errorMessage && (
                          <span style={{ fontSize: 12, color: 'var(--color-error)' }}>{t.errorMessage}</span>
                        )}
                        {t.externalPostUrl && (
                          <a
                            href={t.externalPostUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="btn btn-ghost btn-sm"
                          >
                            View <ExternalLink size={13} />
                          </a>
                        )}
                        {t.status === 'FAILED' && (
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={retryingId === t.id}
                            onClick={() => handleRetry(post.id, t.id)}
                          >
                            {retryingId === t.id ? <span className="spinner" /> : <><RefreshCw size={13} /> Retry</>}
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
