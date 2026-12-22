import { useState, useEffect, useCallback } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes, formatDate } from '@/lib/utils';
import type { ImageResponse, PagedResponse, CollectionResponse } from '@/types';
import MetadataModal from '@/components/media/MetadataModal';
import ImageTransformModal from '@/components/media/ImageTransformModal';
import PublishToSocialsModal from '@/components/social/PublishToSocialsModal';
import type { MediaSelection } from '@/components/social/SocialPublishComposer';
import { Image as ImageIcon, Trash2, ExternalLink, FolderPlus, Info, X, SlidersHorizontal, Search, Share2 } from 'lucide-react';

export default function ImagesPage() {
  const [data, setData] = useState<PagedResponse<ImageResponse> | null>(null);
  const [collections, setCollections] = useState<CollectionResponse[]>([]);
  const [assignImageId, setAssignImageId] = useState<number | null>(null);
  const [inspectImage, setInspectImage] = useState<ImageResponse | null>(null);
  const [transformImage, setTransformImage] = useState<ImageResponse | null>(null);
  const [socialMedia, setSocialMedia] = useState<MediaSelection | null>(null);
  const [selectedCollectionId, setSelectedCollectionId] = useState('');
  const [assigning, setAssigning] = useState(false);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  const load = useCallback(async (p: number, q?: string) => {
    setLoading(true);
    try {
      const res = q
        ? await api.images.search(q, p, 20)
        : await api.images.list(p, 20);
      setData(res);
    } catch {
      toast.error('Failed to load images');
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      setLoading(true);
      try {
        const [res, cols] = await Promise.all([
          search ? api.images.search(search, page, 20) : api.images.list(page, 20),
          api.collections.list().catch(() => [] as CollectionResponse[]),
        ]);
        if (!cancelled) {
          setData(res);
          setCollections(cols);
          if (cols.length > 0 && !selectedCollectionId) {
            setSelectedCollectionId(String(cols[0].id));
          }
        }
      } catch {
        if (!cancelled) toast.error('Failed to load images');
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => { cancelled = true; };
  }, [page, search, toast, selectedCollectionId]);

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    setPage(0);
    load(0, search || undefined);
  };

  const handleAssignCollection = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!assignImageId || !selectedCollectionId) return;
    setAssigning(true);
    try {
      await api.collections.addImage(Number(selectedCollectionId), assignImageId);
      toast.success('Image added to collection');
      setAssignImageId(null);
      load(page, search || undefined);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to add to collection');
    } finally {
      setAssigning(false);
    }
  };

  const handleDelete = async (id: number) => {
    if (!confirm('Delete this image?')) return;
    try {
      await api.images.delete(id);
      toast.success('Image deleted');
      load(page, search || undefined);
    } catch {
      toast.error('Failed to delete image');
    }
  };

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Images</h1>
          <p className="subtitle">{data ? `${data.totalElements} images` : 'Loading...'}</p>
        </div>
        <form onSubmit={handleSearch} className="search-bar">
          <Search size={16} />
          <input
            type="search"
            placeholder="Search images..."
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
          />
        </form>
      </div>

      {loading && !data ? (
        <div className="page-loading"><div className="spinner" /></div>
      ) : data && data.content.length === 0 ? (
        <div className="empty-state">
          <ImageIcon size={48} />
          <h3>No images yet</h3>
          <p>Upload your first image to get started</p>
        </div>
      ) : (
        <>
          <div className="media-grid">
            {data?.content.map((img) => (
              <div
                key={img.id}
                className="media-card"
                role="button"
                tabIndex={0}
                style={{ cursor: 'pointer' }}
                onClick={() => setTransformImage(img)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setTransformImage(img);
                  }
                }}
              >
                <div className="media-card-thumb">
                  <img src={api.images.viewUrl(img.id, { w: 400, h: 250 })} alt={img.name} loading="lazy" />
                </div>
                <div className="media-card-actions">
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Transform Studio"
                    onClick={(e) => {
                      e.stopPropagation();
                      setTransformImage(img);
                    }}
                  >
                    <SlidersHorizontal />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Publish to Socials"
                    onClick={(e) => {
                      e.stopPropagation();
                      setSocialMedia({ type: 'IMAGE', id: img.id, title: img.name });
                    }}
                  >
                    <Share2 />
                  </button>
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="View metadata"
                    onClick={(e) => {
                      e.stopPropagation();
                      setInspectImage(img);
                    }}
                  >
                    <Info />
                  </button>
                  <a
                    href={api.images.viewUrl(img.id)}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="media-card-action-btn"
                    title="Open original"
                    onClick={(e) => e.stopPropagation()}
                  >
                    <ExternalLink />
                  </a>
                  {collections.length > 0 && (
                    <button
                      type="button"
                      className="media-card-action-btn"
                      title="Add to collection"
                      onClick={(e) => {
                        e.stopPropagation();
                        setAssignImageId(img.id);
                      }}
                    >
                      <FolderPlus />
                    </button>
                  )}
                  <button
                    type="button"
                    className="media-card-action-btn"
                    title="Delete"
                    onClick={(e) => { e.stopPropagation(); handleDelete(img.id); }}
                  >
                    <Trash2 />
                  </button>
                </div>
                <div className="media-card-body">
                  <div className="media-card-title">{img.name}</div>
                  <div className="media-card-meta">
                    <span>
                      {formatBytes(img.size)}
                      {img.width && img.height ? ` · ${img.width}×${img.height}` : ''}
                    </span>
                    {img.collectionName ? (
                      <span className="badge badge-default">{img.collectionName}</span>
                    ) : (
                      <span>{formatDate(img.createdAt)}</span>
                    )}
                  </div>
                  <div style={{ marginTop: 6, display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                    <span className={`badge ${img.visibility === 'PRIVATE' ? 'badge-warning' : img.visibility === 'PUBLIC' ? 'badge-success' : 'badge-info'}`} style={{ fontSize: 10 }}>
                      {img.visibility || 'UNLISTED'}
                    </span>
                  </div>
                </div>
              </div>
            ))}
          </div>

          {data && data.totalPages > 1 && (
            <div className="pagination">
              <button
                type="button"
                className="pagination-btn"
                disabled={page === 0}
                onClick={() => setPage(page - 1)}
              >
                Previous
              </button>
              <span className="pagination-info">
                Page {page + 1} of {data.totalPages}
              </span>
              <button
                type="button"
                className="pagination-btn"
                disabled={data.last}
                onClick={() => setPage(page + 1)}
              >
                Next
              </button>
            </div>
          )}
        </>
      )}

      {assignImageId !== null && (
        <div className="modal-overlay" onClick={() => setAssignImageId(null)}>
          <div className="modal-content" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2>Add Image to Collection</h2>
              <button type="button" className="btn btn-ghost btn-icon" onClick={() => setAssignImageId(null)}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleAssignCollection}>
              <div className="modal-body">
                <div className="input-group">
                  <label htmlFor="image-collection">Select Collection</label>
                  <select
                    id="image-collection"
                    className="input"
                    value={selectedCollectionId}
                    onChange={(e) => setSelectedCollectionId(e.target.value)}
                  >
                    {collections.map((col) => (
                      <option key={col.id} value={String(col.id)}>{col.name}</option>
                    ))}
                  </select>
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setAssignImageId(null)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={assigning}>
                  {assigning ? <span className="spinner" /> : 'Add'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      <MetadataModal
        resourceType="image"
        resource={inspectImage}
        onClose={() => setInspectImage(null)}
      />

      <ImageTransformModal
        key={transformImage?.id ?? 'closed'}
        image={transformImage}
        onClose={() => setTransformImage(null)}
        onUpdated={(updated) => {
          setTransformImage(updated);
          setData((prev) =>
            prev
              ? { ...prev, content: prev.content.map((item) => (item.id === updated.id ? updated : item)) }
              : prev
          );
        }}
      />

      <PublishToSocialsModal
        media={socialMedia}
        onClose={() => setSocialMedia(null)}
      />
    </div>
  );
}
