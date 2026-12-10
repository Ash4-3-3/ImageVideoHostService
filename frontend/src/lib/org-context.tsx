import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { OrganizationResponse } from '@/types';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/auth-context';

interface OrgContextType {
  organizations: OrganizationResponse[];
  activeOrgId: number | null;
  activeOrg: OrganizationResponse | null;
  loading: boolean;
  switchOrg: (orgId: number | null) => void;
  refreshOrgs: () => Promise<void>;
}

const ORG_STORAGE_KEY = 'activeOrgId';

function readStoredOrgId(): number | null {
  try {
    const raw = localStorage.getItem(ORG_STORAGE_KEY);
    if (!raw) return null;
    const parsed = Number(raw);
    return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
  } catch {
    return null;
  }
}

const OrgContext = createContext<OrgContextType | undefined>(undefined);

export function OrgProvider({ children }: { children: React.ReactNode }) {
  const { user } = useAuth();
  const [organizations, setOrganizations] = useState<OrganizationResponse[]>([]);
  const [activeOrgId, setActiveOrgId] = useState<number | null>(readStoredOrgId);
  const [loading, setLoading] = useState(false);

  const switchOrg = useCallback((orgId: number | null) => {
    setActiveOrgId(orgId);
    try {
      if (orgId === null) {
        localStorage.removeItem(ORG_STORAGE_KEY);
      } else {
        localStorage.setItem(ORG_STORAGE_KEY, String(orgId));
      }
    } catch {
      // ignore storage errors
    }
  }, []);

  const refreshOrgs = useCallback(async () => {
    if (!user) {
      setOrganizations([]);
      switchOrg(null);
      return;
    }
    setLoading(true);
    try {
      const list = await api.orgs.list();
      setOrganizations(list);
      const current = readStoredOrgId();
      if (current !== null && !list.some((o) => o.id === current)) {
        switchOrg(null);
      }
    } catch {
      // ignore initial fetch failure
    } finally {
      setLoading(false);
    }
  }, [user, switchOrg]);

  useEffect(() => {
    refreshOrgs();
  }, [refreshOrgs]);

  const activeOrg = activeOrgId !== null
    ? organizations.find((o) => o.id === activeOrgId) ?? null
    : null;

  return (
    <OrgContext.Provider value={{ organizations, activeOrgId, activeOrg, loading, switchOrg, refreshOrgs }}>
      {children}
    </OrgContext.Provider>
  );
}

export function useOrg() {
  const ctx = useContext(OrgContext);
  if (!ctx) throw new Error('useOrg must be used within OrgProvider');
  return ctx;
}
