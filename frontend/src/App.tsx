import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from '@/lib/auth-context';
import DashboardLayout from '@/layouts/DashboardLayout';
import LoginPage from '@/pages/LoginPage';
import RegisterPage from '@/pages/RegisterPage';
import DashboardPage from '@/pages/DashboardPage';
import ImagesPage from '@/pages/ImagesPage';
import VideosPage from '@/pages/VideosPage';
import UploadPage from '@/pages/UploadPage';
import CollectionsPage from '@/pages/CollectionsPage';
import CollectionDetailPage from '@/pages/CollectionDetailPage';
import PlayerPage from '@/pages/PlayerPage';
import PlansPage from '@/pages/PlansPage';
import UsagePage from '@/pages/UsagePage';
import SettingsPage from '@/pages/SettingsPage';
import OrganizationsPage from '@/pages/OrganizationsPage';
import InviteAcceptPage from '@/pages/InviteAcceptPage';
import EmbedsPage from '@/pages/EmbedsPage';
import EmbedPlayerPage from '@/pages/EmbedPlayerPage';
import SharedCollectionPage from '@/pages/SharedCollectionPage';
import SocialStudioPage from '@/pages/SocialStudioPage';

function HomeRedirect() {
  const { user } = useAuth();
  return <Navigate to={user ? '/dashboard' : '/login'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/invite/:token" element={<InviteAcceptPage />} />
      <Route path="/embed/:id" element={<EmbedPlayerPage />} />
      <Route path="/share/collection/:token" element={<SharedCollectionPage />} />
      <Route element={<DashboardLayout />}>
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/images" element={<ImagesPage />} />
        <Route path="/videos" element={<VideosPage />} />
        <Route path="/upload" element={<UploadPage />} />
        <Route path="/collections" element={<CollectionsPage />} />
        <Route path="/collections/:id" element={<CollectionDetailPage />} />
        <Route path="/player/:id" element={<PlayerPage />} />
        <Route path="/organizations" element={<OrganizationsPage />} />
        <Route path="/embeds" element={<EmbedsPage />} />
        <Route path="/social" element={<SocialStudioPage />} />
        <Route path="/plans" element={<PlansPage />} />
        <Route path="/usage" element={<UsagePage />} />
        <Route path="/settings" element={<SettingsPage />} />
      </Route>
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  );
}
