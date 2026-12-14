import { useCallback, useMemo, useState } from 'react';
import { ToastContext } from './useToast';

export default function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const removeToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const addToast = useCallback(
    (message, type = 'info', duration = 4000) => {
      const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
      setToasts((prev) => [...prev, { id, message, type }]);
      if (duration > 0) {
        setTimeout(() => removeToast(id), duration);
      }
    },
    [removeToast]
  );

  const value = useMemo(
    () => ({
      toasts,
      removeToast,
      success: (msg) => addToast(msg, 'success'),
      error: (msg) => addToast(msg, 'error', 6000),
      warning: (msg) => addToast(msg, 'warning', 5000),
      info: (msg) => addToast(msg, 'info'),
    }),
    [toasts, removeToast, addToast]
  );

  return <ToastContext.Provider value={value}>{children}</ToastContext.Provider>;
}
