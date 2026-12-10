import { useState, useEffect } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/auth-context';
import { useOrg } from '@/lib/org-context';
import { useToast } from '@/lib/toast-context';
import type { OrganizationInviteResponse } from '@/types';
import { Building2, CheckCircle2 } from 'lucide-react';

export default function InviteAcceptPage() {
  const { token } = useParams<{ token: string }>();
  const { user } = useAuth();
  const { switchOrg, refreshOrgs } = useOrg();
  const toast = useToast();
  const navigate = useNavigate();

  const [invite, setInvite] = useState<OrganizationInviteResponse | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [accepting, setAccepting] = useState(false);

  useEffect(() => {
    if (!token) return;
    api.orgs.getInvite(token)
      .then(setInvite)
      .catch((err) => setError(err instanceof Error ? err.message : 'Invite not found'))
      .finally(() => setLoading(false));
  }, [token]);

  const handleAccept = async () => {
    if (!token) return;
    setAccepting(true);
    try {
      const org = await api.orgs.acceptInvite(token);
      await refreshOrgs();
      switchOrg(org.id);
      toast.success(`Joined ${org.name}`);
      navigate('/organizations');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Could not accept invite');
    } finally {
      setAccepting(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card card-glass slide-up" style={{ maxWidth: 460 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 14 }}>
          <Building2 size={24} style={{ color: 'var(--accent-mid)' }} />
          <span className="logo-text" style={{ margin: 0 }}>STREAMHOST</span>
        </div>

        {loading ? (
          <div className="page-loading"><div className="spinner" /></div>
        ) : error ? (
          <>
            <h1>Invitation Unavailable</h1>
            <p className="subtitle" style={{ marginTop: 8 }}>{error}</p>
            <Link to="/dashboard" className="btn btn-primary" style={{ marginTop: 20 }}>
              Go to Dashboard
            </Link>
          </>
        ) : invite ? (
          <>
            <h1>You&apos;re invited to {invite.organizationName}</h1>
            <p className="subtitle" style={{ marginTop: 8 }}>
              Join workspace as <span className="badge badge-accent">{invite.role}</span>
            </p>
            {user ? (
              <div style={{ marginTop: 24, display: 'flex', flexDirection: 'column', gap: 12 }}>
                <p style={{ fontSize: 13, color: 'var(--color-text-secondary)' }}>
                  Signed in as <strong>{user.email}</strong>
                </p>
                <button type="button" className="btn btn-primary" onClick={handleAccept} disabled={accepting}>
                  <CheckCircle2 size={16} />
                  {accepting ? 'Joining...' : 'Accept Invitation & Enter Workspace'}
                </button>
              </div>
            ) : (
              <div style={{ marginTop: 24, display: 'flex', gap: 10, flexWrap: 'wrap' }}>
                <Link to={`/login?redirect=${encodeURIComponent(`/invite/${token}`)}`} className="btn btn-primary">
                  Sign in to Accept
                </Link>
                <Link to="/register" className="btn btn-secondary">
                  Create Account
                </Link>
              </div>
            )}
          </>
        ) : null}
      </div>
    </div>
  );
}
