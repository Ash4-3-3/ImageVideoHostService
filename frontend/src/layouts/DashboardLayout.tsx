import { Navigate, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '@/lib/auth-context';
import { useTheme } from '@/lib/theme-context';
import { useOrg } from '@/lib/org-context';
import {
  LayoutDashboard,
  Image,
  Video,
  Upload,
  FolderOpen,
  Building2,
  Code2,
  Share2,
  CreditCard,
  BarChart3,
  Settings,
  LogOut,
  Sun,
  Moon,
  Layers,
} from 'lucide-react';

const navItems = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/images', label: 'Images', icon: Image },
  { to: '/videos', label: 'Videos', icon: Video },
  { to: '/collections', label: 'Collections', icon: FolderOpen },
  { to: '/upload', label: 'Upload', icon: Upload },
  { to: '/organizations', label: 'Organizations', icon: Building2 },
  { to: '/embeds', label: 'Embeds', icon: Code2 },
  { to: '/social', label: 'Social Studio', icon: Share2 },
  { to: '/plans', label: 'Plans', icon: CreditCard },
  { to: '/usage', label: 'Usage', icon: BarChart3 },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export default function DashboardLayout() {
  const { user, logout } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const { organizations, activeOrgId, switchOrg } = useOrg();
  const navigate = useNavigate();

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <>
      <aside className="sidebar">
        <div className="sidebar-brand-row">
          <span className="sidebar-brand-title">StreamHost</span>
          <span className="badge badge-accent">Studio</span>
        </div>

        <div className="sidebar-workspace">
          <label className="workspace-select-wrap" title="Switch active workspace">
            <Layers size={15} style={{ color: 'var(--accent-mid)', flexShrink: 0 }} />
            <select
              aria-label="Active workspace"
              className="workspace-select"
              value={activeOrgId === null ? '' : String(activeOrgId)}
              onChange={(e) => switchOrg(e.target.value ? Number(e.target.value) : null)}
            >
              <option value="">Personal Vault</option>
              {organizations.map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name} ({org.myRole})
                </option>
              ))}
            </select>
          </label>
        </div>

        <nav className="sidebar-nav">
          <div className="sidebar-section-label">Menu</div>
          {navItems.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
            >
              <Icon />
              {label}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button
            type="button"
            className="theme-toggle-btn"
            onClick={toggleTheme}
            aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}
          >
            <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              {theme === 'dark' ? <Sun size={15} /> : <Moon size={15} />}
              {theme === 'dark' ? 'Light Mode' : 'Dark Mode'}
            </span>
            <span className="badge badge-default" style={{ fontSize: 10 }}>
              {theme.toUpperCase()}
            </span>
          </button>

          <div className="sidebar-user" onClick={handleLogout} title="Sign out">
            <div className="sidebar-avatar">
              {(user.name || user.email).charAt(0).toUpperCase()}
            </div>
            <div className="sidebar-user-info">
              <div className="sidebar-user-name">{user.name || 'User'}</div>
              <div className="sidebar-user-email">{user.email}</div>
            </div>
            <LogOut size={16} style={{ color: 'var(--color-text-tertiary)' }} />
          </div>
        </div>
      </aside>

      <main className="main-content fade-in">
        <div key={activeOrgId ?? 'personal'}>
          <Outlet />
        </div>
      </main>
    </>
  );
}
