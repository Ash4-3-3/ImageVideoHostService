'use client';

import { useState, useEffect } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import type { CollectionResponse } from '@/types';
import { FolderOpen, Plus, Image as ImageIcon, Video, X } from 'lucide-react';

export default function CollectionsPage() {
  const [collections, setCollections] = useState<CollectionResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [showCreate, setShowCreate] = useState(false);
  const [newName, setNewName] = useState('');
  const [creating, setCreating] = useState(false);
  const toast = useToast();

  const load = async () => {
    try {
      const res = await api.collections.list();
      setCollections(res);
    } catch {
      toast.error('Failed to load collections');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await api.collections.list();
        if (!cancelled) setCollections(res);
      } catch {
        if (!cancelled) toast.error('Failed to load collections');
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => { cancelled = true; };
  }, [toast]);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim()) return;
    setCreating(true);
    try {
      await api.collections.create(newName.trim());
      toast.success('Collection created');
      setNewName('');
      setShowCreate(false);
      load();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to create collection');
    } finally {
      setCreating(false);
    }
  };

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Collections</h1>
          <p className="subtitle">{collections.length} collections</p>
        </div>
        <button className="btn btn-primary" onClick={() => setShowCreate(true)}>
          <Plus size={16} /> New Collection
        </button>
      </div>

      {/* Create Modal */}
      {showCreate && (
        <div className="modal-overlay" onClick={() => setShowCreate(false)}>
          <div className="modal-content" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2>Create Collection</h2>
              <button className="btn btn-ghost btn-icon" onClick={() => setShowCreate(false)}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleCreate}>
              <div className="modal-body">
                <div className="input-group">
                  <label htmlFor="collection-name">Collection Name</label>
                  <input
                    id="collection-name"
                    className="input"
                    placeholder="My Collection"
                    value={newName}
                    onChange={(e) => setNewName(e.target.value)}
                    autoFocus
                    required
                  />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={creating}>
                  {creating ? <span className="spinner" /> : 'Create'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {loading ? (
        <div className="page-loading"><div className="spinner" /></div>
      ) : collections.length === 0 ? (
        <div className="empty-state">
          <FolderOpen size={48} />
          <h3>No collections yet</h3>
          <p>Create a collection to organize your media</p>
        </div>
      ) : (
        <div className="media-grid">
          {collections.map((col) => (
            <Link key={col.id} href={`/collections/${col.id}`} className="card card-hoverable" style={{ cursor: 'pointer' }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16 }}>
                <div style={{
                  width: 44, height: 44, borderRadius: 'var(--radius-md)',
                  background: 'var(--gradient-accent)', display: 'flex',
                  alignItems: 'center', justifyContent: 'center'
                }}>
                  <FolderOpen size={22} color="#fff" />
                </div>
                <div>
                  <div style={{ fontSize: 16, fontWeight: 600 }}>{col.name}</div>
                </div>
              </div>
              <div style={{ display: 'flex', gap: 16 }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 13, color: 'var(--color-text-tertiary)' }}>
                  <ImageIcon size={14} /> {col.imageCount} images
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: 13, color: 'var(--color-text-tertiary)' }}>
                  <Video size={14} /> {col.videoCount} videos
                </div>
              </div>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
