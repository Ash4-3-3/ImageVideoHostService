import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '@/lib/api';
import { useToast } from '@/lib/toast-context';
import type { SocialAccountResponse } from '@/types';
import SocialPublishComposer, { MediaSelection } from './SocialPublishComposer';
import { X, Share2 } from 'lucide-react';

interface PublishToSocialsModalProps {
  media: MediaSelection | null;
  onClose: () => void;
}

export default function PublishToSocialsModal({ media, onClose }: PublishToSocialsModalProps) {
  const [accounts, setAccounts] = useState<SocialAccountResponse[]>([]);
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const toast = useToast();

  useEffect(() => {
    if (!media) return;
    let cancelled = false;
    setLoading(true);
    api.social.accounts()
      .then((list) => {
        if (!cancelled) setAccounts(list);
      })
      .catch(() => {
        if (!cancelled) toast.error('Failed to load social accounts');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => { cancelled = true; };
  }, [media, toast]);

  if (!media) return null;

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-content" style={{ maxWidth: 640 }} onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2 style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <Share2 size={18} /> Publish to Socials
          </h2>
          <button type="button" className="btn btn-ghost btn-icon" onClick={onClose}>
            <X size={18} />
          </button>
        </div>
        <div className="modal-body" style={{ maxHeight: '78vh', overflowY: 'auto' }}>
          {loading ? (
            <div className="page-loading"><div className="spinner" /></div>
          ) : (
            <SocialPublishComposer
              accounts={accounts}
              initialMedia={media}
              onGoConnect={() => {
                onClose();
                navigate('/social');
              }}
              onPublished={() => {
                onClose();
                navigate('/social');
              }}
            />
          )}
        </div>
      </div>
    </div>
  );
}
