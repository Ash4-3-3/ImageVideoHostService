import { useState, useEffect } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDateTime, formatDuration } from '@/lib/utils';
import type { ImageResponse, VideoResponse } from '@/types';
import { Copy, ExternalLink, KeyRound } from 'lucide-react';

interface ResourceMetadataPanelProps {
  resourceType: 'image' | 'video';
  resource: ImageResponse | VideoResponse;
}

interface MetadataEntry {
  label: string;
  value: string;
  mono?: boolean;
}

interface LinkEntry {
  label: string;
  url: string;
}

export default function ResourceMetadataPanel({
  resourceType,
  resource,
}: ResourceMetadataPanelProps) {
  const [presignedUrl, setPresignedUrl] = useState<string | null>(null);
  const [loadingPresigned, setLoadingPresigned] = useState(false);
  const toast = useToast();

  useEffect(() => {
    setPresignedUrl(null);
  }, [resourceType, resource.id]);

  const copyText = async (value: string, label: string) => {
    try {
      await navigator.clipboard.writeText(value);
      toast.info(`${label} copied`);
    } catch {
      toast.error('Clipboard copy failed');
    }
  };

  const handleFetchPresigned = async () => {
    setLoadingPresigned(true);
    try {
      const res = resourceType === 'image'
        ? await api.images.getPresignedUrl(resource.id)
        : await api.videos.getPresignedUrl(resource.id);
      setPresignedUrl(res.url);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to generate presigned URL');
    } finally {
      setLoadingPresigned(false);
    }
  };

  const entries: MetadataEntry[] = [
    { label: 'ID', value: String(resource.id), mono: true },
    { label: 'Type', value: resource.contentType || '—' },
    { label: 'Size', value: formatBytes(resource.size) },
    {
      label: 'Dimensions',
      value: resource.width && resource.height ? `${resource.width} × ${resource.height}` : '—',
    },
    { label: 'Collection', value: resource.collectionName || 'None' },
    { label: 'Created', value: formatDateTime(resource.createdAt) },
    { label: 'Updated', value: formatDateTime(resource.updatedAt) },
    {
      label: 'SHA-256',
      value: resource.checksumSha256 ? `${resource.checksumSha256.slice(0, 16)}…` : '—',
      mono: true,
    },
  ];

  const links: LinkEntry[] = [{ label: 'CDN / Asset Link', url: resource.link }];

  if (resourceType === 'video') {
    const vid = resource as VideoResponse;
    entries.splice(
      4,
      0,
      { label: 'Duration', value: formatDuration(vid.duration) },
      { label: 'Transcode Status', value: vid.transcodeStatus || 'NOT_STARTED' },
      {
        label: 'Codecs',
        value: vid.videoCodec ? `${vid.videoCodec} / ${vid.audioCodec || 'none'}` : '—',
      },
      {
        label: 'Renditions',
        value: vid.renditions?.length ? vid.renditions.join(', ') : '—',
      }
    );
    if (vid.hlsPlaylistUrl) {
      links.push({ label: 'HLS Playlist', url: vid.hlsPlaylistUrl });
    }
    if (vid.dashManifestUrl) {
      links.push({ label: 'DASH Manifest', url: vid.dashManifestUrl });
    }
    if (vid.thumbnailUrl) {
      links.push({ label: 'Thumbnail', url: vid.thumbnailUrl });
    }
  }

  if (presignedUrl) {
    links.push({ label: '1h Signed URL', url: presignedUrl });
  }

  return (
    <div>
      <div className="metadata-grid">
        {entries.map((entry) => (
          <div key={entry.label} className="metadata-item">
            <div className="metadata-label">{entry.label}</div>
            <div
              className="metadata-value"
              style={entry.mono ? { fontFamily: 'monospace' } : undefined}
            >
              {entry.value}
            </div>
          </div>
        ))}
      </div>

      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: 10, gap: 8, flexWrap: 'wrap' }}>
        <div className="metadata-label" style={{ marginBottom: 0 }}>Resource URLs</div>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={handleFetchPresigned}
          disabled={loadingPresigned}
        >
          <KeyRound size={14} /> {loadingPresigned ? 'Generating...' : 'Generate 1h Signed URL'}
        </button>
      </div>

      <div className="metadata-links">
        {links.map((item) => (
          <div key={item.label} className="metadata-link-row">
            <span style={{ fontSize: 12, fontWeight: 600, minWidth: 112 }}>{item.label}</span>
            <code title={item.url}>{item.url}</code>
            <button
              type="button"
              className="btn btn-ghost btn-icon btn-sm"
              title={`Copy ${item.label}`}
              onClick={() => copyText(item.url, item.label)}
            >
              <Copy size={14} />
            </button>
            <a
              href={item.url}
              target="_blank"
              rel="noopener noreferrer"
              className="btn btn-ghost btn-icon btn-sm"
              title={`Open ${item.label}`}
            >
              <ExternalLink size={14} />
            </a>
          </div>
        ))}
      </div>

      <details>
        <summary style={{ cursor: 'pointer', fontSize: 13, color: 'var(--color-text-secondary)' }}>
          Raw JSON Metadata
        </summary>
        <pre className="metadata-json">{JSON.stringify(resource, null, 2)}</pre>
      </details>
    </div>
  );
}
