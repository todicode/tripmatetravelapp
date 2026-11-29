import React from 'react';
import AuthScreen from './src/auth/AuthScreen';
import { authApiBaseUrl } from './src/auth/authConfig';
import { setImageBase } from './src/trips/tripApi';
import { ThemeProvider } from './src/theme/AppTheme';
import { ToastProvider } from './src/theme/Toast';

setImageBase(authApiBaseUrl);
export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <AuthScreen />
      </ToastProvider>
    </ThemeProvider>
  );
}
