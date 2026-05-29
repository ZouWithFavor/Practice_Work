# Vue Frontend

Independent Vue 3 + Vite frontend for the GCAN fake news detection system.

## Development

From the repository root:

```powershell
.\start-frontend.ps1
```

Or start it manually:

```powershell
cd frontend-vue
npm install
npm run dev
```

The Vite dev server runs on `http://127.0.0.1:5173/` by default and proxies `/api/*` to `http://127.0.0.1:8080`.

## Build

```powershell
cd frontend-vue
npm run build
```

If the built frontend is hosted on a different origin from the Java gateway, set `VITE_API_BASE_URL` so requests target the backend explicitly.
