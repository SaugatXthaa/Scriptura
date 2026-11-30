
import fs from 'node:fs'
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
    {
      // The Base44 plugin injects its own alias ("@/" → "/src/", the platform
      // layout) through its config hook; an object alias replaces the array
      // above during `vite build`, and Vite's alias plugin rewrites ids before
      // user hooks. This pre-plugin therefore rewrites BOTH the original "@/…"
      // ids and the already-rewritten "/src/…" ids to project-root paths, so a
      // standalone `vite build` works with this flattened export. (The Base44
      // platform restores the src/ layout on import, where its own alias wins.)
      name: "scriptura-root-alias",
      enforce: "pre",
      resolveId(source, importer) {
        if (!source || !importer) return null;
        const root = fileURLToPath(new URL('.', import.meta.url));
        let rest = null;
        if (source.startsWith("@/")) rest = source.slice(2);
        else if (source.startsWith("/src/")) rest = source.slice(5);
        else if (/^\/(components|lib|hooks|pages|integrations|entities)\//.test(source)) rest = source.slice(1);
        if (!rest || rest.startsWith("?")) return null;
        // This export is fully flattened: "@/components/ui/toaster" on the
        // platform is simply "toaster.jsx" at the root. Try the full relative
        // path first, then progressively strip leading directory segments
        // (components/, ui/, lib/, hooks/, …) until a real file is found.
        const segments = rest.split("/");
        for (let i = 0; i < segments.length; i++) {
          const base = `${root}/${segments.slice(i).join("/")}`;
          const candidates = /\.\w{1,4}$/.test(base)
            ? [base]
            : [
                `${base}.jsx`, `${base}.tsx`, `${base}.js`, `${base}.ts`, `${base}.css`, `${base}.json`,
                `${base}/index.jsx`, `${base}/index.tsx`, `${base}/index.js`, `${base}/index.ts`,
              ];
          for (const candidate of candidates) {
            try {
              if (fs.existsSync(candidate) && fs.statSync(candidate).isFile()) return candidate;
            } catch { /* try next */ }
          }
        }
        return null; // fall through to the normal pipeline (npm packages, virtual ids, …)
      },
    },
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
