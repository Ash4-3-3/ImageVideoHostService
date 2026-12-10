import { useState } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import type { ImageResponse, Visibility } from '@/types';
import { X, Copy, ExternalLink, Sparkles, Shield } from 'lucide-react';

interface ImageTransformModalProps {
  image: ImageResponse | null;
  onClose: () => void;
  onUpdated: (updated: ImageResponse) => void;
}

export default function ImageTransformModal({ image, onClose, onUpdated }: ImageTransformModalProps) {
  const toast = useToast();
  const [width, setWidth] = useState<string>('');
  const [height, setHeight] = useState<string>('');
  const [fit, setFit] = useState<string>('contain');
  const [format, setFormat] = useState<string>('');
  const [quality, setQuality] = useState<number>(80);

  const [visibility, setVisibility] = useState<Visibility>(image?.visibility || 'UNLISTED');
  const [allowedDomains, setAllowedDomains] = useState<string>(image?.allowedEmbedDomains || '');
  const [savingSettings, setSavingSettings] = useState(false);

  if (!image) return null;

  const opts = {
    w: width ? Number(width) : undefined,
    h: height ? Number(height) : undefined,
    fit: width || height ? fit : undefined,
    format: format || undefined,
    quality: quality !== 80 || format || width || height ? quality : undefined,
  };
  const liveUrl = api.images.viewUrl(image.id, opts);

  const applyPreset = (preset: 'original' | 'avatar' | 'thumb' | 'hd-webp' | 'mobile') => {
    if (preset === 'original') {
      setWidth('');
      setHeight('');
      setFit('contain');
      setFormat('');
      setQuality(80);
    } else if (preset === 'avatar') {
      setWidth('256');
      setHeight('256');
      setFit('cover');
      setFormat('webp');
      setQuality(85);
    } else if (preset === 'thumb') {
      setWidth('400');
      setHeight('250');
      setFit('cover');
      setFormat('webp');
      setQuality(80);
    } else if (preset === 'hd-webp') {
      setWidth('1280');
      setHeight('');
      setFit('contain');
      setFormat('webp');
      setQuality(85);
    } else {
      setWidth('720');
      setHeight('');
      setFit('contain');
      setFormat('jpeg');
      setQuality(75);
    }
  };

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(liveUrl);
      toast.success('Transformed URL copied');
    } catch {
      toast.error('Could not copy URL');
    }
  };

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingSettings(true);
    try {
      const updated = await api.images.updateSettings(image.id, {
        visibility,
        allowedEmbedDomains: allowedDomains,
      });
      onUpdated(updated);
      toast.success('Image access settings updated');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to update settings');
    } finally {
      setSavingSettings(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-content"
        style={{ maxWidth: 880, width: '95%' }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Sparkles size={18} style={{ color: 'var(--accent-mid)' }} />
            <h2>Transform Studio — {image.name}</h2>
          </div>
          <button type="button" className="btn btn-ghost btn-icon" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <div className="modal-body" style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => applyPreset('original')}>Original</button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => applyPreset('avatar')}>Avatar (256×256)</button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => applyPreset('thumb')}>Thumb WebP (400×250)</button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => applyPreset('hd-webp')}>HD WebP (1280w)</button>
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => applyPreset('mobile')}>Mobile (720w)</button>
          </div>

          <div className="transform-studio-grid">
            <div>
              <div className="transform-preview-box">
                <img src={liveUrl} alt={image.name} />
              </div>
              <div style={{ marginTop: 12, display: 'flex', gap: 8, alignItems: 'center' }}>
                <input className="input" value={liveUrl} readOnly style={{ fontSize: 12 }} />
                <button type="button" className="btn btn-primary btn-sm" onClick={handleCopy}>
                  <Copy size={14} /> Copy
                </button>
                <a
                  href={liveUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="btn btn-secondary btn-sm"
                  title="Open in new tab"
                >
                  <ExternalLink size={14} />
                </a>
              </div>
            </div>

            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
                <div className="input-group">
                  <label htmlFor="ts-width">Width (px)</label>
                  <input
                    id="ts-width"
                    type="number"
                    min={1}
                    max={4096}
                    className="input"
                    placeholder="Auto"
                    value={width}
                    onChange={(e) => setWidth(e.target.value)}
                  />
                </div>
                <div className="input-group">
                  <label htmlFor="ts-height">Height (px)</label>
                  <input
                    id="ts-height"
                    type="number"
                    min={1}
                    max={4096}
                    className="input"
                    placeholder="Auto"
                    value={height}
                    onChange={(e) => setHeight(e.target.value)}
                  />
                </div>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
                <div className="input-group">
                  <label htmlFor="ts-fit">Fit Mode</label>
                  <select id="ts-fit" className="input" value={fit} onChange={(e) => setFit(e.target.value)}>
                    <option value="contain">contain</option>
                    <option value="cover">cover</option>
                    <option value="stretch">stretch</option>
                  </select>
                </div>
                <div className="input-group">
                  <label htmlFor="ts-format">Format</label>
                  <select id="ts-format" className="input" value={format} onChange={(e) => setFormat(e.target.value)}>
                    <option value="">Original</option>
                    <option value="webp">WebP</option>
                    <option value="jpeg">JPEG</option>
                    <option value="png">PNG</option>
                  </select>
                </div>
              </div>

              <div className="input-group">
                <label htmlFor="ts-quality">Quality: {quality}%</label>
                <input
                  id="ts-quality"
                  type="range"
                  min={10}
                  max={100}
                  value={quality}
                  onChange={(e) => setQuality(Number(e.target.value))}
                />
              </div>

              <form onSubmit={handleSaveSettings} style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: 12, display: 'flex', flexDirection: 'column', gap: 10 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 13, fontWeight: 600 }}>
                  <Shield size={14} /> Access &amp; Domain Allowlist
                </div>
                <div className="input-group">
                  <label htmlFor="ts-visibility">Visibility</label>
                  <select
                    id="ts-visibility"
                    className="input"
                    value={visibility}
                    onChange={(e) => setVisibility(e.target.value as Visibility)}
                  >
                    <option value="UNLISTED">UNLISTED (Shareable by direct link/embed)</option>
                    <option value="PUBLIC">PUBLIC</option>
                    <option value="PRIVATE">PRIVATE (Owner / Org members only)</option>
                  </select>
                </div>
                <div className="input-group">
                  <label htmlFor="ts-domains">Allowed Embed Domains (optional CSV)</label>
                  <input
                    id="ts-domains"
                    className="input"
                    placeholder="https://app.example.com, *.mysite.io"
                    value={allowedDomains}
                    onChange={(e) => setAllowedDomains(e.target.value)}
                  />
                </div>
                <button type="submit" className="btn btn-secondary btn-sm" disabled={savingSettings}>
                  {savingSettings ? 'Saving...' : 'Save Access Settings'}
                </button>
              </form>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
