import { useState, useEffect } from 'react';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/auth-context';
import { useToast } from '@/lib/toast-context';
import type { PlanInfo } from '@/types';
import { Check, Sparkles } from 'lucide-react';

export default function PlansPage() {
  const { user, updatePlan } = useAuth();
  const [plans, setPlans] = useState<PlanInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [upgrading, setUpgrading] = useState<string | null>(null);
  const toast = useToast();

  useEffect(() => {
    api.plans.list()
      .then(setPlans)
      .catch(() => toast.error('Failed to load plans'))
      .finally(() => setLoading(false));
  }, [toast]);

  const handleUpgrade = async (planName: string) => {
    if (planName === user?.plan) return;
    setUpgrading(planName);
    try {
      await api.plans.upgrade(planName as 'FREE' | 'PRO' | 'BUSINESS');
      updatePlan(planName as 'FREE' | 'PRO' | 'BUSINESS');
      toast.success(`Plan updated to ${planName}`);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Upgrade failed');
    } finally {
      setUpgrading(null);
    }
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
      <div className="page-header" style={{ textAlign: 'center', display: 'block', marginBottom: 40 }}>
        <h1 style={{ fontSize: 32, marginBottom: 8 }}>Choose your plan</h1>
        <p className="subtitle">Scale your media hosting as you grow</p>
      </div>

      <div className="plans-grid">
        {plans.map((plan) => {
          const isCurrent = user?.plan === plan.name;
          return (
            <div
              key={plan.name}
              className={`card plan-card${isCurrent ? ' current' : ''}`}
            >
              {isCurrent && (
                <div style={{ position: 'absolute', top: 16, right: 16 }}>
                  <span className="badge badge-accent">Current</span>
                </div>
              )}

              <div className="plan-card-name">{plan.name}</div>
              <div className="plan-card-price">
                {plan.price.replace('/mo', '')}<span>/mo</span>
              </div>

              <ul className="plan-card-features">
                {plan.features.map((feat, i) => (
                  <li key={i}>
                    <Check size={16} /> {feat}
                  </li>
                ))}
              </ul>

              {isCurrent ? (
                <button type="button" className="btn btn-secondary" disabled style={{ width: '100%' }}>
                  Current Plan
                </button>
              ) : (
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{ width: '100%' }}
                  onClick={() => handleUpgrade(plan.name)}
                  disabled={upgrading === plan.name}
                >
                  {upgrading === plan.name ? (
                    <span className="spinner" />
                  ) : (
                    <>
                      <Sparkles size={16} />
                      {plan.name === 'FREE' ? 'Downgrade' : 'Upgrade'} to {plan.name}
                    </>
                  )}
                </button>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
}
