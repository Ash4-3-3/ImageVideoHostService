import { useState, useEffect } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatDate } from '@/lib/utils';
import type { ApiKey } from '@/types';
import { Key, Plus, Trash2, Eye, EyeOff, Copy } from 'lucide-react';

export default function SettingsPage() {
  const [keys, setKeys] = useState<ApiKey[]>([]);
  const [loading, setLoading] = useState(true);
  const [newKeyName, setNewKeyName] = useState('');
  const [creating, setCreating] = useState(false);
  const [showKey, setShowKey] = useState<Record<number, boolean>>({});
  const toast = useToast();

  const load = async () => {
    try {
      const res = await api.auth.getApiKeys();
      setKeys(res);
    } catch {
      toast.error('Failed to load API keys');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await api.auth.getApiKeys();
        if (!cancelled) setKeys(res);
      } catch {
        if (!cancelled) toast.error('Failed to load API keys');
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => { cancelled = true; };
  }, [toast]);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newKeyName.trim()) return;
    setCreating(true);
    try {
      await api.auth.createApiKey(newKeyName.trim());
      toast.success('API key created');
      setNewKeyName('');
      load();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to create key');
    } finally {
      setCreating(false);
    }
  };

  const handleRevoke = async (id: number) => {
    if (!confirm('Revoke this API key? This cannot be undone.')) return;
    try {
      await api.auth.revokeApiKey(id);
      toast.success('API key revoked');
      load();
    } catch {
      toast.error('Failed to revoke key');
    }
  };

  const copyKey = (value: string) => {
    navigator.clipboard.writeText(value);
    toast.info('API key copied to clipboard');
  };

  const maskKey = (value: string) => {
    if (value.length <= 8) return '••••••••';
    return value.slice(0, 4) + '••••••••' + value.slice(-4);
  };

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Settings</h1>
          <p className="subtitle">Manage your API keys</p>
        </div>
      </div>

      <div className="card" style={{ marginBottom: 24 }}>
        <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 16 }}>Create API Key</h3>
        <form onSubmit={handleCreate} style={{ display: 'flex', gap: 12, alignItems: 'flex-end' }}>
          <div className="input-group" style={{ flex: 1 }}>
            <label htmlFor="key-name">Key Name</label>
            <input
              id="key-name"
              className="input"
              placeholder="e.g., Production Key"
              value={newKeyName}
              onChange={(e) => setNewKeyName(e.target.value)}
              required
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={creating} style={{ height: 42 }}>
            {creating ? <span className="spinner" /> : <><Plus size={16} /> Create</>}
          </button>
        </form>
      </div>

      {loading ? (
        <div className="page-loading"><div className="spinner" /></div>
      ) : keys.length === 0 ? (
        <div className="empty-state">
          <Key size={48} />
          <h3>No API keys</h3>
          <p>Create an API key to authenticate your applications</p>
        </div>
      ) : (
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Key</th>
                <th>Created</th>
                <th>Status</th>
                <th style={{ width: 100 }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {keys.map((key) => (
                <tr key={key.id}>
                  <td style={{ fontWeight: 500 }}>{key.name}</td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <code style={{
                        fontSize: 13,
                        background: 'var(--bg-tertiary)',
                        padding: '2px 8px',
                        borderRadius: 'var(--radius-sm)',
                        fontFamily: 'monospace',
                      }}>
                        {showKey[key.id] ? key.keyValue : maskKey(key.keyValue)}
                      </code>
                      <button
                        type="button"
                        className="btn btn-ghost btn-icon btn-sm"
                        onClick={() => setShowKey((prev) => ({ ...prev, [key.id]: !prev[key.id] }))}
                        title={showKey[key.id] ? 'Hide' : 'Show'}
                      >
                        {showKey[key.id] ? <EyeOff size={14} /> : <Eye size={14} />}
                      </button>
                      <button
                        type="button"
                        className="btn btn-ghost btn-icon btn-sm"
                        onClick={() => copyKey(key.keyValue)}
                        title="Copy"
                      >
                        <Copy size={14} />
                      </button>
                    </div>
                  </td>
                  <td style={{ color: 'var(--color-text-tertiary)' }}>{formatDate(key.createdAt)}</td>
                  <td>
                    <span className={`badge ${key.active ? 'badge-success' : 'badge-error'}`}>
                      {key.active ? 'Active' : 'Revoked'}
                    </span>
                  </td>
                  <td>
                    {key.active && (
                      <button
                        type="button"
                        className="btn btn-danger btn-sm"
                        onClick={() => handleRevoke(key.id)}
                      >
                        <Trash2 size={14} /> Revoke
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
