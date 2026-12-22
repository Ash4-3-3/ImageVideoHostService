import { useState, useRef, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { api } from '@/lib/api';
import { useOrg } from '@/lib/org-context';
import { useToast } from '@/lib/toast-context';
import { formatBytes } from '@/lib/utils';
import PublishToSocialsModal from '@/components/social/PublishToSocialsModal';
import type { MediaSelection } from '@/components/social/SocialPublishComposer';
import { Upload as UploadIcon, Image as ImageIcon, Video, X, Check, FileUp, Share2 } from 'lucide-react';

interface UploadItem {
  id: string;
  file: File;
  type: 'image' | 'video';
  title: string;
  description: string;
  progress: number;
  status: 'pending' | 'uploading' | 'done' | 'error';
  result?: { id: number };
  error?: string;
}

function detectType(file: File): 'image' | 'video' {
  return file.type.startsWith('video/') ? 'video' : 'image';
}

export default function UploadPage() {
  const [items, setItems] = useState<UploadItem[]>([]);
  const [isDragOver, setIsDragOver] = useState(false);
  const [socialMedia, setSocialMedia] = useState<MediaSelection | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const { activeOrg } = useOrg();
  const toast = useToast();

  const addFiles = useCallback((files: FileList | File[]) => {
    const newItems: UploadItem[] = Array.from(files).map((file) => ({
      id: crypto.randomUUID(),
      file,
      type: detectType(file),
      title: file.name.replace(/\.[^.]+$/, ''),
      description: '',
      progress: 0,
      status: 'pending',
    }));
    setItems((prev) => [...prev, ...newItems]);
  }, []);

  const updateItem = (id: string, updates: Partial<UploadItem>) => {
    setItems((prev) => prev.map((it) => (it.id === id ? { ...it, ...updates } : it)));
  };

  const removeItem = (id: string) => {
    setItems((prev) => prev.filter((it) => it.id !== id));
  };

  const uploadItem = async (item: UploadItem) => {
    updateItem(item.id, { status: 'uploading', progress: 0 });
    try {
      let result: { id: number };
      if (item.type === 'image') {
        result = await api.images.upload(item.file, (pct) => updateItem(item.id, { progress: pct }));
      } else {
        result = await api.videos.upload(
          item.file,
          { title: item.title, description: item.description },
          (pct) => updateItem(item.id, { progress: pct })
        );
      }
      updateItem(item.id, { status: 'done', progress: 100, result });
      toast.success(`${item.type === 'image' ? 'Image' : 'Video'} uploaded successfully`);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Upload failed';
      updateItem(item.id, { status: 'error', error: msg });
      toast.error(msg);
    }
  };

  const uploadAll = () => {
    items.filter((it) => it.status === 'pending').forEach(uploadItem);
  };

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    setIsDragOver(false);
    if (e.dataTransfer.files.length) addFiles(e.dataTransfer.files);
  };

  const pendingCount = items.filter((it) => it.status === 'pending').length;

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Upload Media</h1>
          <p className="subtitle">
            Uploading into{' '}
            <span className="badge badge-accent">
              {activeOrg ? `${activeOrg.name} (${activeOrg.myRole})` : 'Personal Vault'}
            </span>
          </p>
        </div>
        {pendingCount > 0 && (
          <button type="button" className="btn btn-primary" onClick={uploadAll}>
            <UploadIcon size={16} /> Upload {pendingCount} file{pendingCount > 1 ? 's' : ''}
          </button>
        )}
      </div>

      <div
        className={`dropzone${isDragOver ? ' active' : ''}`}
        onDragOver={(e) => { e.preventDefault(); setIsDragOver(true); }}
        onDragLeave={() => setIsDragOver(false)}
        onDrop={handleDrop}
        onClick={() => fileRef.current?.click()}
      >
        <div className="dropzone-icon">
          <FileUp size={48} />
        </div>
        <h3>Drop files here or <span className="browse-link">browse</span></h3>
        <p>Supports images (JPEG, PNG, WebP, GIF) and videos (MP4, WebM, MOV, AVI)</p>
        <input
          ref={fileRef}
          type="file"
          multiple
          accept="image/*,video/*"
          style={{ display: 'none' }}
          onChange={(e) => { if (e.target.files) addFiles(e.target.files); }}
        />
      </div>

      {items.length > 0 && (
        <div style={{ marginTop: 24, display: 'flex', flexDirection: 'column', gap: 10 }}>
          {items.map((item) => (
            <div key={item.id} className="upload-item">
              <div className="upload-item-icon">
                {item.type === 'image' ? <ImageIcon size={20} /> : <Video size={20} />}
              </div>
              <div className="upload-item-info">
                <div className="upload-item-name">
                  {item.status === 'pending' ? (
                    <input
                      className="input"
                      style={{ padding: '4px 8px', fontSize: 13, width: '100%' }}
                      value={item.title}
                      onChange={(e) => updateItem(item.id, { title: e.target.value })}
                      placeholder="Title"
                    />
                  ) : (
                    item.title
                  )}
                </div>
                <div className="upload-item-size">{formatBytes(item.file.size)}</div>
              </div>

              {item.status === 'uploading' && (
                <div className="upload-item-progress">
                  <div className="progress-bar">
                    <div className="progress-bar-fill" style={{ width: `${item.progress}%` }} />
                  </div>
                  <span style={{ fontSize: 12, color: 'var(--color-text-tertiary)', marginTop: 4 }}>
                    {item.progress}%
                  </span>
                </div>
              )}

              {item.status === 'done' && (
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <span className="badge badge-success"><Check size={12} /> Done</span>
                  {item.result && (
                    <>
                      <Link
                        to={item.type === 'video' ? `/player/${item.result.id}` : '/images'}
                        className="btn btn-ghost btn-sm"
                      >
                        View
                      </Link>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => setSocialMedia({
                          type: item.type === 'video' ? 'VIDEO' : 'IMAGE',
                          id: item.result!.id,
                          title: item.title,
                        })}
                      >
                        <Share2 size={13} /> Publish
                      </button>
                    </>
                  )}
                </div>
              )}

              {item.status === 'error' && (
                <span className="badge badge-error">Failed</span>
              )}

              {item.status === 'pending' && (
                <div style={{ display: 'flex', gap: 4 }}>
                  <button type="button" className="btn btn-primary btn-sm" onClick={() => uploadItem(item)}>
                    Upload
                  </button>
                  <button type="button" className="btn btn-ghost btn-sm btn-icon" onClick={() => removeItem(item.id)}>
                    <X size={14} />
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      <PublishToSocialsModal
        media={socialMedia}
        onClose={() => setSocialMedia(null)}
      />
    </div>
  );
}
