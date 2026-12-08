import { useSyncExternalStore } from 'react';

/** true mientras la media query se cumpla (ej. '(max-width: 900px)'). */
export default function useMediaQuery(query) {
  return useSyncExternalStore(
    (avisar) => {
      const mql = window.matchMedia(query);
      mql.addEventListener('change', avisar);
      return () => mql.removeEventListener('change', avisar);
    },
    () => window.matchMedia(query).matches,
    () => false,
  );
}
