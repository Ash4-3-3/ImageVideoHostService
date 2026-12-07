'use client';

import { useState, useEffect } from 'react';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import { formatBytes } from '@/lib/utils';
import type { UsageSummary } from '@/types';
import { HardDrive, Wifi, Layers } from 'lucide-react';

export default function UsagePage() {
  const [usage, setUsage] = useState<UsageSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const toast = useToast();

  useEffect(() => {
    api.usage.summary()
      .then(setUsage)
      .catch(() => toast.error('Failed to load usage'))
      .finally(() => setLoading(false));
  }, [toast]);

  if (loading) {
    return (
      <div className="page-container">
        <div className="page-loading"><div className="spinner" /></div>
      </div>
    );
  }

  if (!usage) return null;

  const quotas = [
    {
      label: 'Storage',
      icon: HardDrive,
      used: formatBytes(usage.storage.used),
      limit: usage.storage.limit < 0 ? 'Unlimited' : formatBytes(usage.storage.limit),
      pct: usage.storage.percentage,
    },
    {
      label: 'Bandwidth',
      icon: Wifi,
      used: formatBytes(usage.bandwidth.used),
      limit: usage.bandwidth.limit < 0 ? 'Unlimited' : formatBytes(usage.bandwidth.limit),
      pct: usage.bandwidth.percentage,
    },
    {
      label: 'Transforms',
      icon: Layers,
      used: usage.transforms.used.toLocaleString(),
      limit: usage.transforms.limit < 0 ? 'Unlimited' : usage.transforms.limit.toLocaleString(),
      pct: usage.transforms.percentage,
    },
  ];

  const getLevel = (pct: number) => pct >= 90 ? 'danger' : pct >= 70 ? 'warning' : 'safe';

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Usage</h1>
          <p className="subtitle">
            {usage.periodFrom} — {usage.periodTo} · <span className="badge badge-accent">{usage.plan}</span>
          </p>
        </div>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
        {quotas.map((q) => {
          const Icon = q.icon;
          return (
            <div key={q.label} className="card quota-card">
              <div className="quota-header">
                <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                  <div style={{
                    width: 36, height: 36, borderRadius: 'var(--radius-md)',
                    background: 'var(--bg-tertiary)', display: 'flex',
                    alignItems: 'center', justifyContent: 'center',
                    color: 'var(--accent-mid)',
                  }}>
                    <Icon size={18} />
                  </div>
                  <span className="quota-label">{q.label}</span>
                </div>
                <span className="quota-value">{q.used} / {q.limit}</span>
              </div>
              {q.limit !== 'Unlimited' && (
                <div className="quota-bar">
                  <div
                    className={`quota-bar-fill ${getLevel(q.pct)}`}
                    style={{ width: `${Math.min(100, q.pct)}%` }}
                  />
                </div>
              )}
              <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)', textAlign: 'right' }}>
                {q.limit === 'Unlimited' ? 'Unlimited' : `${q.pct}% used`}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
