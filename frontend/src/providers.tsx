import React from 'react';
import { AuthProvider } from '@/lib/auth-context';
import { ToastProvider } from '@/lib/toast-context';
import { ThemeProvider } from '@/lib/theme-context';
import { OrgProvider } from '@/lib/org-context';

export function Providers({ children }: { children: React.ReactNode }) {
  return (
    <ThemeProvider>
      <AuthProvider>
        <OrgProvider>
          <ToastProvider>{children}</ToastProvider>
        </OrgProvider>
      </AuthProvider>
    </ThemeProvider>
  );
}
