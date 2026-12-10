import { useState, useEffect, useCallback } from 'react';
import { api } from '@/lib/api';
import { useOrg } from '@/lib/org-context';
import { useToast } from '@/lib/toast-context';
import { formatDate } from '@/lib/utils';
import type {
  OrganizationResponse,
  OrganizationMemberResponse,
  OrganizationInviteResponse,
  OrgRole,
} from '@/types';
import { Building2, Plus, UserPlus, Link2, Copy, Trash2, Check, X, Shield, Search } from 'lucide-react';

export default function OrganizationsPage() {
  const { organizations, activeOrgId, switchOrg, refreshOrgs } = useOrg();
  const toast = useToast();

  const [selectedOrgId, setSelectedOrgId] = useState<number | null>(activeOrgId);
  const [members, setMembers] = useState<OrganizationMemberResponse[]>([]);
  const [invites, setInvites] = useState<OrganizationInviteResponse[]>([]);
  const [loadingDetails, setLoadingDetails] = useState(false);

  // Create org modal
  const [search, setSearch] = useState('');
  const [showCreate, setShowCreate] = useState(false);
  const [orgName, setOrgName] = useState('');
  const [orgSlug, setOrgSlug] = useState('');
  const [orgDomains, setOrgDomains] = useState('');
  const [creating, setCreating] = useState(false);

  // Add member
  const [memberEmail, setMemberEmail] = useState('');
  const [memberRole, setMemberRole] = useState<OrgRole>('EDITOR');
  const [addingMember, setAddingMember] = useState(false);

  // Invite link
  const [inviteRole, setInviteRole] = useState<OrgRole>('EDITOR');
  const [creatingInvite, setCreatingInvite] = useState(false);

  // Edit org settings
  const [editName, setEditName] = useState('');
  const [editDomains, setEditDomains] = useState('');
  const [savingOrg, setSavingOrg] = useState(false);

  const selectedOrg: OrganizationResponse | null =
    organizations.find((o) => o.id === selectedOrgId) || organizations[0] || null;

  useEffect(() => {
    if (!selectedOrgId && organizations.length > 0) {
      setSelectedOrgId(activeOrgId ?? organizations[0].id);
    }
  }, [organizations, activeOrgId, selectedOrgId]);

  const loadDetails = useCallback(async (org: OrganizationResponse) => {
    setLoadingDetails(true);
    setEditName(org.name);
    setEditDomains(org.allowedEmbedDomains || '');
    try {
      const mList = await api.orgs.listMembers(org.id);
      setMembers(mList);
      if (org.myRole === 'OWNER' || org.myRole === 'ADMIN') {
        const iList = await api.orgs.listInvites(org.id);
        setInvites(iList);
      } else {
        setInvites([]);
      }
    } catch {
      toast.error('Failed to load organization details');
    } finally {
      setLoadingDetails(false);
    }
  }, [toast]);

  useEffect(() => {
    if (selectedOrg) {
      loadDetails(selectedOrg);
    } else {
      setMembers([]);
      setInvites([]);
    }
  }, [selectedOrg, loadDetails]);

  const handleCreateOrg = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!orgName.trim()) return;
    setCreating(true);
    try {
      const created = await api.orgs.create({
        name: orgName.trim(),
        slug: orgSlug.trim() || undefined,
        allowedEmbedDomains: orgDomains.trim() || undefined,
      });
      await refreshOrgs();
      setSelectedOrgId(created.id);
      switchOrg(created.id);
      setOrgName('');
      setOrgSlug('');
      setOrgDomains('');
      setShowCreate(false);
      toast.success(`Workspace "${created.name}" created`);
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to create organization');
    } finally {
      setCreating(false);
    }
  };

  const handleUpdateOrg = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedOrg) return;
    setSavingOrg(true);
    try {
      await api.orgs.update(selectedOrg.id, {
        name: editName.trim() || selectedOrg.name,
        allowedEmbedDomains: editDomains,
      });
      await refreshOrgs();
      toast.success('Organization settings saved');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to update organization');
    } finally {
      setSavingOrg(false);
    }
  };

  const handleAddMember = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedOrg || !memberEmail.trim()) return;
    setAddingMember(true);
    try {
      await api.orgs.addMember(selectedOrg.id, memberEmail.trim(), memberRole);
      setMemberEmail('');
      await refreshOrgs();
      await loadDetails(selectedOrg);
      toast.success('Member added to organization');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to add member');
    } finally {
      setAddingMember(false);
    }
  };

  const handleRoleChange = async (memberId: number, role: OrgRole) => {
    if (!selectedOrg) return;
    try {
      await api.orgs.updateMemberRole(selectedOrg.id, memberId, role);
      await loadDetails(selectedOrg);
      toast.success('Member role updated');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Could not update role');
    }
  };

  const handleRemoveMember = async (memberId: number) => {
    if (!selectedOrg || !confirm('Remove this member from the organization?')) return;
    try {
      await api.orgs.removeMember(selectedOrg.id, memberId);
      await refreshOrgs();
      await loadDetails(selectedOrg);
      toast.success('Member removed');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to remove member');
    }
  };

  const handleCreateInvite = async () => {
    if (!selectedOrg) return;
    setCreatingInvite(true);
    try {
      const inv = await api.orgs.createInvite(selectedOrg.id, inviteRole);
      setInvites((prev) => [inv, ...prev]);
      const link = `${window.location.origin}/invite/${inv.token}`;
      await navigator.clipboard.writeText(link).catch(() => {});
      toast.success('Invite link generated & copied to clipboard');
    } catch (err) {
      toast.error(err instanceof Error ? err.message : 'Failed to create invite link');
    } finally {
      setCreatingInvite(false);
    }
  };

  const canManage = selectedOrg?.myRole === 'OWNER' || selectedOrg?.myRole === 'ADMIN';

  const filteredOrgs = organizations.filter((org) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      org.name.toLowerCase().includes(q) ||
      org.slug.toLowerCase().includes(q) ||
      (org.ownerEmail && org.ownerEmail.toLowerCase().includes(q))
    );
  });

  return (
    <div className="page-container slide-up">
      <div className="page-header">
        <div>
          <h1>Organizations</h1>
          <p className="subtitle">
            Collaborate with shared media vaults, role-based access, and owner-backed quotas
          </p>
        </div>
        <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
          <form onSubmit={(e) => e.preventDefault()} className="search-bar" style={{ width: 260 }}>
            <Search size={16} />
            <input
              type="search"
              placeholder="Search organizations..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </form>
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
            <Plus size={16} /> New Organization
          </button>
        </div>
      </div>

      {organizations.length === 0 ? (
        <div className="empty-state">
          <Building2 size={48} />
          <h3>No organizations yet</h3>
          <p>Create an organization to share media libraries and invites with teammates</p>
        </div>
      ) : filteredOrgs.length === 0 ? (
        <div className="empty-state">
          <Building2 size={48} />
          <h3>No matching organizations</h3>
          <p>Try a different organization name or slug</p>
        </div>
      ) : (
        <div style={{ display: 'grid', gridTemplateColumns: 'minmax(240px, 280px) minmax(0, 1fr)', gap: 20, alignItems: 'start' }}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {filteredOrgs.map((org) => {
              const isSelected = selectedOrg?.id === org.id;
              const isActiveWorkspace = activeOrgId === org.id;
              return (
                <div
                  key={org.id}
                  className="card"
                  style={{
                    cursor: 'pointer',
                    borderColor: isSelected ? 'var(--accent-mid)' : undefined,
                    padding: 16,
                  }}
                  onClick={() => setSelectedOrgId(org.id)}
                >
                  <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 8 }}>
                    <div style={{ fontWeight: 600, fontSize: 15 }}>{org.name}</div>
                    <span className="badge badge-accent">{org.myRole}</span>
                  </div>
                  <div style={{ fontSize: 12, color: 'var(--color-text-tertiary)', marginTop: 4 }}>
                    /{org.slug} · {org.memberCount} member{org.memberCount === 1 ? '' : 's'}
                  </div>
                  <div style={{ marginTop: 10, display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                    <span className="badge badge-default" style={{ fontSize: 10 }}>{org.ownerPlan} Plan</span>
                    {isActiveWorkspace ? (
                      <span className="badge badge-success" style={{ fontSize: 11 }}>
                        <Check size={11} /> Active Vault
                      </span>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={(e) => {
                          e.stopPropagation();
                          switchOrg(org.id);
                          toast.success(`Switched workspace to ${org.name}`);
                        }}
                      >
                        Switch Here
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          {selectedOrg && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
              <div className="card">
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
                  <div>
                    <h2 style={{ fontSize: 18, fontWeight: 600 }}>{selectedOrg.name}</h2>
                    <p style={{ fontSize: 13, color: 'var(--color-text-secondary)' }}>
                      Owner: {selectedOrg.ownerEmail} ({selectedOrg.ownerPlan} plan)
                    </p>
                  </div>
                  <button
                    type="button"
                    className={`btn btn-sm ${activeOrgId === selectedOrg.id ? 'btn-secondary' : 'btn-primary'}`}
                    onClick={() => switchOrg(activeOrgId === selectedOrg.id ? null : selectedOrg.id)}
                  >
                    {activeOrgId === selectedOrg.id ? 'Switch to Personal Vault' : 'Use This Workspace'}
                  </button>
                </div>

                {canManage && (
                  <form onSubmit={handleUpdateOrg} style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 12, alignItems: 'end' }}>
                    <div className="input-group">
                      <label htmlFor="org-edit-name">Organization Name</label>
                      <input id="org-edit-name" className="input" value={editName} onChange={(e) => setEditName(e.target.value)} />
                    </div>
                    <div className="input-group">
                      <label htmlFor="org-edit-domains">Default Allowed Embed Domains (CSV)</label>
                      <input
                        id="org-edit-domains"
                        className="input"
                        placeholder="https://app.company.com, *.company.com"
                        value={editDomains}
                        onChange={(e) => setEditDomains(e.target.value)}
                      />
                    </div>
                    <button type="submit" className="btn btn-primary" disabled={savingOrg}>
                      {savingOrg ? 'Saving...' : 'Save Settings'}
                    </button>
                  </form>
                )}
              </div>

              <div className="card">
                <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 14, display: 'flex', alignItems: 'center', gap: 8 }}>
                  <Shield size={16} /> Members ({members.length})
                </h3>

                {canManage && (
                  <form onSubmit={handleAddMember} style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginBottom: 16 }}>
                    <input
                      type="email"
                      className="input"
                      style={{ flex: 1, minWidth: 220 }}
                      placeholder="Registered user email..."
                      value={memberEmail}
                      onChange={(e) => setMemberEmail(e.target.value)}
                      required
                    />
                    <select className="input" style={{ width: 130 }} value={memberRole} onChange={(e) => setMemberRole(e.target.value as OrgRole)}>
                      {selectedOrg.myRole === 'OWNER' && <option value="ADMIN">ADMIN</option>}
                      <option value="EDITOR">EDITOR</option>
                      <option value="VIEWER">VIEWER</option>
                    </select>
                    <button type="submit" className="btn btn-primary" disabled={addingMember}>
                      <UserPlus size={15} /> {addingMember ? 'Adding...' : 'Add Member'}
                    </button>
                  </form>
                )}

                {loadingDetails ? (
                  <div className="page-loading"><div className="spinner" /></div>
                ) : (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                    {members.map((m) => (
                      <div
                        key={m.id}
                        style={{
                          display: 'flex', alignItems: 'center', justifyContent: 'space-between',
                          gap: 12, padding: '10px 12px', borderRadius: 'var(--radius-md)',
                          background: 'var(--bg-surface)', border: '1px solid var(--border-subtle)',
                        }}
                      >
                        <div>
                          <div style={{ fontWeight: 500, fontSize: 14 }}>{m.name}</div>
                          <div style={{ fontSize: 12, color: 'var(--color-text-secondary)' }}>{m.email} · Joined {formatDate(m.joinedAt)}</div>
                        </div>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          {m.role === 'OWNER' || !canManage ? (
                            <span className="badge badge-accent">{m.role}</span>
                          ) : (
                            <select
                              aria-label={`Role for ${m.email}`}
                              className="input"
                              style={{ width: 115, padding: '4px 8px', fontSize: 12 }}
                              value={m.role}
                              onChange={(e) => handleRoleChange(m.id, e.target.value as OrgRole)}
                            >
                              {selectedOrg.myRole === 'OWNER' && <option value="ADMIN">ADMIN</option>}
                              <option value="EDITOR">EDITOR</option>
                              <option value="VIEWER">VIEWER</option>
                            </select>
                          )}
                          {canManage && m.role !== 'OWNER' && (
                            <button type="button" className="btn btn-ghost btn-icon" title="Remove member" onClick={() => handleRemoveMember(m.id)}>
                              <Trash2 size={15} />
                            </button>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {canManage && (
                <div className="card">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10, marginBottom: 14 }}>
                    <h3 style={{ fontSize: 16, fontWeight: 600, display: 'flex', alignItems: 'center', gap: 8 }}>
                      <Link2 size={16} /> Shareable Invite Links
                    </h3>
                    <div style={{ display: 'flex', gap: 8 }}>
                      <select className="input" style={{ width: 120 }} value={inviteRole} onChange={(e) => setInviteRole(e.target.value as OrgRole)}>
                        {selectedOrg.myRole === 'OWNER' && <option value="ADMIN">ADMIN</option>}
                        <option value="EDITOR">EDITOR</option>
                        <option value="VIEWER">VIEWER</option>
                      </select>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={handleCreateInvite} disabled={creatingInvite}>
                        <Plus size={14} /> {creatingInvite ? 'Generating...' : 'Generate Invite Link'}
                      </button>
                    </div>
                  </div>

                  {invites.length === 0 ? (
                    <p style={{ fontSize: 13, color: 'var(--color-text-tertiary)' }}>No invite links generated yet.</p>
                  ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                      {invites.map((inv) => {
                        const inviteUrl = `${window.location.origin}/invite/${inv.token}`;
                        return (
                          <div
                            key={inv.id}
                            style={{
                              display: 'flex', alignItems: 'center', justifyContent: 'space-between',
                              gap: 10, padding: '8px 12px', borderRadius: 'var(--radius-md)',
                              background: 'var(--bg-surface)', border: '1px solid var(--border-subtle)', flexWrap: 'wrap',
                            }}
                          >
                            <div style={{ minWidth: 200 }}>
                              <div style={{ fontSize: 13, fontWeight: 500 }}>
                                Role: <span className="badge badge-default">{inv.role}</span>{' '}
                                {inv.acceptedAt ? (
                                  <span className="badge badge-success">Accepted by {inv.acceptedByEmail}</span>
                                ) : (
                                  <span className="badge badge-info">Expires {formatDate(inv.expiresAt)}</span>
                                )}
                              </div>
                            </div>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={() => {
                                navigator.clipboard.writeText(inviteUrl);
                                toast.success('Invite link copied');
                              }}
                            >
                              <Copy size={13} /> Copy Invite URL
                            </button>
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      )}

      {showCreate && (
        <div className="modal-overlay" onClick={() => setShowCreate(false)}>
          <div className="modal-content" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2>Create Organization</h2>
              <button type="button" className="btn btn-ghost btn-icon" onClick={() => setShowCreate(false)}>
                <X size={18} />
              </button>
            </div>
            <form onSubmit={handleCreateOrg}>
              <div className="modal-body" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                <div className="input-group">
                  <label htmlFor="new-org-name">Organization Name</label>
                  <input id="new-org-name" className="input" placeholder="Acme Studios" value={orgName} onChange={(e) => setOrgName(e.target.value)} required autoFocus />
                </div>
                <div className="input-group">
                  <label htmlFor="new-org-slug">Slug (optional)</label>
                  <input id="new-org-slug" className="input" placeholder="acme-studios" value={orgSlug} onChange={(e) => setOrgSlug(e.target.value)} />
                </div>
                <div className="input-group">
                  <label htmlFor="new-org-domains">Default Allowed Embed Domains (optional CSV)</label>
                  <input id="new-org-domains" className="input" placeholder="https://acme.com, *.acme.com" value={orgDomains} onChange={(e) => setOrgDomains(e.target.value)} />
                </div>
              </div>
              <div className="modal-footer">
                <button type="button" className="btn btn-secondary" onClick={() => setShowCreate(false)}>Cancel</button>
                <button type="submit" className="btn btn-primary" disabled={creating}>
                  {creating ? 'Creating...' : 'Create Organization'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
