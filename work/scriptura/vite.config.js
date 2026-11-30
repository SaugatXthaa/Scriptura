
import base44 from '@base44/vite-plugin'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { fileURLToPath } from 'node:url'

// https://vite.dev/config/
export default defineConfig({
  logLevel: 'error', // Suppress warnings, only show errors
  resolve: {
    alias: [
      // Files in this export live at the project root. "@/components/bible/X", "@/lib/X",
      // "@/hooks/X" etc. all resolve to "<root>/X" (the Base44 platform restores the src/
      // layout on import; this keeps standalone `vite build` working as well).
      {
        find: /^@\/(components|lib|hooks|pages|integrations|entities)\//,
        replacement: fileURLToPath(new URL('.', import.meta.url)),
      },
      {
        find: /^@\//,
        replacement: fileURLToPath(new URL('.', import.meta.url)),
      },
    ],
  },
  plugins: [
    base44({
      // Support for legacy code that imports the base44 SDK with @/integrations, @/entities, etc.
      // can be removed if the code has been updated to use the new SDK imports from @base44/sdk
      legacySDKImports: process.env.BASE44_LEGACY_SDK_IMPORTS === 'true',
      hmrNotifier: true,
      navigationNotifier: true,
      analyticsTracker: true,
      visualEditAgent: true
    }),
    react(),
  ]
});