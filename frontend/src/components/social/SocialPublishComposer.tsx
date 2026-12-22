import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import type {
  ImageResponse,
  SocialAccountResponse,
  SocialPlatform,
  SocialPostFormat,
  SocialPostResponse,
  VideoResponse,
} from '@/types';
import { Send, Smartphone, ChevronDown, ChevronUp } from 'lucide-react';

export interface MediaSelection {
  type: 'IMAGE' | 'VIDEO';
  id: number;
  title: string;
}

interface SocialPublishComposerProps {
  accounts: SocialAccountResponse[];
  initialMedia?: MediaSelection;
  onPublished: (post: SocialPostResponse) => void;
  onGoConnect?: () => void;
}

const DEFAULT_FORMATS: Record<SocialPlatform, { video: SocialPostFormat; image: SocialPostFormat }> = {
  YOUTUBE: { video: 'SHORT', image: 'POST' },
  INSTAGRAM: { video: 'REEL', image: 'POST' },
  TIKTOK: { video: 'TIKTOK', image: 'POST' },
  X: { video: 'POST', image: 'POST' },
};

const FORMAT_OPTIONS: Record<SocialPlatform, SocialPostFormat[]> = {
  YOUTUBE: ['SHORT', 'POST'],
  INSTAGRAM: ['REEL', 'POST'],
  TIKTOK: ['TIKTOK', 'POST'],
  X: ['POST'],
};

export default function SocialPublishComposer({
  accounts,
  initialMedia,
  onPublished,
  onGoConnect,
}: SocialPublishComposerProps) {
  const toast = useToast();
  const [videos, setVideos] = useState<VideoResponse[]>([]);
  const [images, setImages] = useState<ImageResponse[]>([]);
  const [selectedMediaKey, setSelectedMediaKey] = useState<string>(
    initialMedia ? `${initialMedia.type}:${initialMedia.id}` : ''
  );

  const [caption, setCaption] = useState('');
  const [hashtags, setHashtags] = useState('#streamhost #creator');
  const [vertical9x16, setVertical9x16] = useState(true);
  const [verticalCropMode, setVerticalCropMode] = useState<'blur' | 'crop'>('blur');
  const [selectedIds, setSelectedIds] = useState<Record<number, boolean>>({});
  const [formats, setFormats] = useState<Record<number, SocialPostFormat>>({});
  const [customCaptions, setCustomCaptions] = useState<Record<number, string>>({});
  const [showOverrides, setShowOverrides] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (initialMedia) {
      setSelectedMediaKey(`${initialMedia.type}:${initialMedia.id}`);
      return;
    }
    let cancelled = false;
    (async () => {
      try {
        const [vids, imgs] = await Promise.all([
          api.videos.list(0, 50),
          api.images.list(0, 50),
        ]);
        if (cancelled) return;
        setVideos(vids.content);
        setImages(imgs.content);
        if (vids.content.length > 0) {
          setSelectedMediaKey(`VIDEO:${vids.content[0].id}`);
        } else if (imgs.content.length > 0) {
          setSelectedMediaKey(`IMAGE:${imgs.content[0].id}`);
        }
      } catch {
        // handled by parent
      }
    })();
    return () => { cancelled = true; };
  }, [initialMedia]);

  useEffect(() => {
    setSelectedIds((prev) => {
      const next: Record<number, boolean> = {};
      accounts.forEach((a) => {
        next[a.id] = prev[a.id] ?? true;
      });
      return next;
    });
  }, [accounts]);

  const parsedMedia = (() => {
    if (initialMedia) return initialMedia;
    if (!selectedMediaKey.includes(':')) return null;
    const [type, idStr] = selectedMediaKey.split(':');
    const id = Number(idStr);
    if (type === 'VIDEO') {
      const v = videos.find((item) => item.id === id);
      return { type: 'VIDEO' as const, id, title: v?.title || `Video #${id}` };
    }
    const img = images.find((item) => item.id === id);
    return { type: 'IMAGE' as const, id, title: img?.name || `Image #${id}` };
  })();

  const isVideo = parsedMedia?.type === 'VIDEO';

  const eligibleAccounts = accounts.filter((acc) => {
    if (!selectedIds[acc.id]) return false;
    if (!isVideo && acc.platform === 'YOUTUBE') return false;
    return true;
  });

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!parsedMedia) {
      toast.error('Please select an image or video first');
      return;
    }
    if (eligibleAccounts.length === 0) {
      toast.error('Select at least one compatible connected account');
      return;
    }

    setSubmitting(true);
    try {
      const res = await api.social.publish({
        mediaType: parsedMedia.type,
        mediaId: parsedMedia.id,
        caption,
        hashtags,
        verticalFormat9x16: isVideo && vertical9x16,
        verticalCropMode,
        targets: eligibleAccounts.map((acc) => ({
          accountId: acc.id,
          postFormat: formats[acc.id] || (isVideo ? DEFAULT_FORMATS[acc.platform].video : DEFAULT_FORMATS[acc.platform].image),
          customCaption: customCaptions[acc.id]?.trim() || undefined,
        })),
      });
      toast.success(`Publishing to ${res.targets.length} account(s)`);
      onPublished(res);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to submit social post');
    } finally {
      setSubmitting(false);
    }
  };

  if (accounts.length === 0) {
    return (
      <div className="card" style={{ textAlign: 'center', padding: 32 }}>
        <p style={{ color: 'var(--color-text-secondary)', marginBottom: 12 }}>
          No social accounts connected in this workspace yet.
        </p>
        {onGoConnect && (
          <button type="button" className="btn btn-primary" onClick={onGoConnect}>
            Connect Social Accounts
          </button>
        )}
      </div>
    );
  }

  return (
    <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {initialMedia ? (
        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <span className="badge badge-accent">{initialMedia.type}</span>
          <strong style={{ fontSize: 14 }}>{initialMedia.title}</strong>
        </div>
      ) : (
        <div className="input-group">
          <label htmlFor="social-media-select">Media Asset</label>
          <select
            id="social-media-select"
            className="input"
            value={selectedMediaKey}
            onChange={(e) => setSelectedMediaKey(e.target.value)}
            required
          >
            {videos.length > 0 && (
              <optgroup label="Videos">
                {videos.map((v) => (
                  <option key={`v-${v.id}`} value={`VIDEO:${v.id}`}>
                    Video: {v.title}
                  </option>
                ))}
              </optgroup>
            )}
            {images.length > 0 && (
              <optgroup label="Images">
                {images.map((img) => (
                  <option key={`i-${img.id}`} value={`IMAGE:${img.id}`}>
                    Image: {img.name}
                  </option>
                ))}
              </optgroup>
            )}
          </select>
        </div>
      )}

      <div className="input-group">
        <label htmlFor="social-caption">Caption</label>
        <textarea
          id="social-caption"
          className="input"
          rows={3}
          style={{ resize: 'vertical' }}
          placeholder="Write a caption for your post..."
          value={caption}
          onChange={(e) => setCaption(e.target.value)}
        />
      </div>

      <div className="input-group">
        <label htmlFor="social-hashtags">Hashtags</label>
        <input
          id="social-hashtags"
          className="input"
          placeholder="#reels #shorts #creator"
          value={hashtags}
          onChange={(e) => setHashtags(e.target.value)}
        />
      </div>

      {isVideo && (
        <div
          className="card"
          style={{
            padding: 14,
            background: 'var(--bg-tertiary)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 12,
            flexWrap: 'wrap',
          }}
        >
          <label style={{ display: 'flex', alignItems: 'center', gap: 10, cursor: 'pointer', fontSize: 14 }}>
            <input
              type="checkbox"
              checked={vertical9x16}
              onChange={(e) => setVertical9x16(e.target.checked)}
            />
            <Smartphone size={16} />
            <span>
              <strong>9:16 Vertical Auto-Format</strong> (1080×1920 for Reels, Shorts &amp; TikTok)
            </span>
          </label>
          {vertical9x16 && (
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              <label htmlFor="vertical-mode" style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>
                Framing
              </label>
              <select
                id="vertical-mode"
                className="input"
                style={{ width: 'auto', padding: '4px 10px', fontSize: 13 }}
                value={verticalCropMode}
                onChange={(e) => setVerticalCropMode(e.target.value as 'blur' | 'crop')}
              >
                <option value="blur">Blurred Background</option>
                <option value="crop">Center Crop</option>
              </select>
            </div>
          )}
        </div>
      )}

      <div>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 8 }}>
          <span style={{ fontSize: 13, fontWeight: 600 }}>Target Accounts</span>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => setShowOverrides((v) => !v)}
          >
            {showOverrides ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            Per-platform overrides
          </button>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {accounts.map((acc) => {
            const incompatible = !isVideo && acc.platform === 'YOUTUBE';
            const checked = Boolean(selectedIds[acc.id]) && !incompatible;
            const currentFormat = formats[acc.id]
              || (isVideo ? DEFAULT_FORMATS[acc.platform].video : DEFAULT_FORMATS[acc.platform].image);

            return (
              <div
                key={acc.id}
                style={{
                  border: '1px solid var(--border-subtle)',
                  borderRadius: 'var(--radius-md)',
                  padding: 12,
                  opacity: incompatible ? 0.55 : 1,
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap' }}>
                  <label style={{ display: 'flex', alignItems: 'center', gap: 10, cursor: incompatible ? 'not-allowed' : 'pointer' }}>
                    <input
                      type="checkbox"
                      checked={checked}
                      disabled={incompatible}
                      onChange={(e) => setSelectedIds((prev) => ({ ...prev, [acc.id]: e.target.checked }))}
                    />
                    <span className="badge badge-default">{acc.platform}</span>
                    <span style={{ fontWeight: 500, fontSize: 14 }}>{acc.accountHandle}</span>
                    {acc.sandbox && <span className="badge badge-info">Sandbox</span>}
                    {incompatible && (
                      <span style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>
                        Video only
                      </span>
                    )}
                  </label>

                  {checked && (
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <label htmlFor={`format-${acc.id}`} style={{ fontSize: 12, color: 'var(--color-text-tertiary)' }}>
                        Format
                      </label>
                      <select
                        id={`format-${acc.id}`}
                        className="input"
                        style={{ width: 'auto', padding: '4px 10px', fontSize: 12 }}
                        value={currentFormat}
                        onChange={(e) => setFormats((prev) => ({
                          ...prev,
                          [acc.id]: e.target.value as SocialPostFormat,
                        }))}
                      >
                        {FORMAT_OPTIONS[acc.platform].map((fmt) => (
                          <option key={fmt} value={fmt}>{fmt}</option>
                        ))}
                      </select>
                    </div>
                  )}
                </div>

                {showOverrides && checked && (
                  <div className="input-group" style={{ marginTop: 10 }}>
                    <label htmlFor={`override-${acc.id}`} style={{ fontSize: 12 }}>
                      Custom caption for {acc.platform} (optional)
                    </label>
                    <input
                      id={`override-${acc.id}`}
                      className="input"
                      style={{ fontSize: 13 }}
                      placeholder="Leave blank to use shared caption"
                      value={customCaptions[acc.id] || ''}
                      onChange={(e) => setCustomCaptions((prev) => ({ ...prev, [acc.id]: e.target.value }))}
                    />
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </div>

      <button type="submit" className="btn btn-primary btn-lg" disabled={submitting || eligibleAccounts.length === 0}>
        {submitting ? <span className="spinner" /> : <><Send size={16} /> Publish to {eligibleAccounts.length} Selected</>}
      </button>
    </form>
  );
}
