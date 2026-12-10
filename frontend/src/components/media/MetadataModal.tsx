import { useEffect, useRef } from 'react';
import type { ImageResponse, VideoResponse } from '@/types';
import ResourceMetadataPanel from './ResourceMetadataPanel';
import { X } from 'lucide-react';

interface MetadataModalProps {
  resourceType: 'image' | 'video';
  resource: ImageResponse | VideoResponse | null;
  onClose: () => void;
}

export default function MetadataModal({
  resourceType,
  resource,
  onClose,
}: MetadataModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (resource && !dialog.open) {
      dialog.showModal();
    } else if (!resource && dialog.open) {
      dialog.close();
    }
  }, [resource]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog || 'closedBy' in HTMLDialogElement.prototype) return;

    const handleClick = (event: MouseEvent) => {
      if (event.target !== dialog) return;
      const rect = dialog.getBoundingClientRect();
      const inside =
        rect.top <= event.clientY &&
        event.clientY <= rect.top + rect.height &&
        rect.left <= event.clientX &&
        event.clientX <= rect.left + rect.width;
      if (!inside) {
        dialog.close();
      }
    };

    dialog.addEventListener('click', handleClick);
    return () => dialog.removeEventListener('click', handleClick);
  }, []);

  const title = resource
    ? resourceType === 'image'
      ? (resource as ImageResponse).name
      : (resource as VideoResponse).title
    : '';

  return (
    <dialog
      ref={dialogRef}
      className="metadata-dialog"
      aria-labelledby="metadata-dialog-title"
      onClose={onClose}
      {...({ closedby: 'any' } as Record<string, string>)}
    >
      {resource && (
        <>
          <div className="modal-header">
            <h1 id="metadata-dialog-title" style={{ fontSize: 18, fontWeight: 600 }}>
              {title}
            </h1>
            <button
              type="button"
              className="btn btn-ghost btn-icon"
              aria-label="Close metadata dialog"
              autoFocus
              onClick={() => dialogRef.current?.close()}
            >
              <X size={18} />
            </button>
          </div>
          <ResourceMetadataPanel resourceType={resourceType} resource={resource} />
        </>
      )}
    </dialog>
  );
}
