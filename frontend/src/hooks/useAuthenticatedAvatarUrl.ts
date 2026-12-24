import { useEffect, useState } from 'react';
import { api } from '../services/api';

/**
 * Fetches the authenticated user's avatar from the JWT-protected GridFS endpoint
 * using the shared Axios instance and returns a revocable object URL for <img>.
 */
export function useAuthenticatedAvatarUrl(avatarUrl?: string | null): string | null {
  const [objectUrl, setObjectUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!avatarUrl) {
      setObjectUrl(null);
      return;
    }

    let cancelled = false;
    let createdUrl: string | null = null;

    api
      .get<Blob>(avatarUrl, { responseType: 'blob' })
      .then((res) => {
        if (cancelled) return;
        if (!res.data || res.data.size === 0) {
          setObjectUrl(null);
          return;
        }
        createdUrl = URL.createObjectURL(res.data);
        setObjectUrl(createdUrl);
      })
      .catch(() => {
        if (!cancelled) {
          setObjectUrl(null);
        }
      });

    return () => {
      cancelled = true;
      if (createdUrl) {
        URL.revokeObjectURL(createdUrl);
      }
    };
  }, [avatarUrl]);

  return objectUrl;
}
