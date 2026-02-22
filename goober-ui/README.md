# Goober UI

React frontend for managing goober records. Supports OAuth (Auth0) for authentication.

## Tech Stack

- **React 19**
- **Vite 7**
- **React Router 7**
- **Auth0 React SDK** – OAuth (optional; runs in dev mode without)
- **ESLint**

## Features

- **List all entries** – View all records from the database with pagination (50 per page)
- **Search** – Search for items by keyword within the JSON data
- **Add item** – Create new records with arbitrary JSON data
- **Update item** – Edit existing records via modal
- **Mark for deletion** – Soft-delete records (sets `deleted_at`; optional "Show deleted" toggle)

## Prerequisites

- Node.js 18+
- Goober API running (default: `http://localhost:8080`)

## Quick Start

### Development (no OAuth)

Without Auth0 configuration, the app runs in **dev mode** and skips login. Useful for local development.

```bash
cd goober-ui
npm install
npm run dev
```

Open **http://localhost:5173**. The Vite dev server proxies `/api` to the Goober backend at port 8080.

### Production with OAuth (Auth0)

When `VITE_AUTH0_DOMAIN` and `VITE_AUTH0_CLIENT_ID` are set, the app uses Auth0 for login. Users must authenticate before accessing records.

## OAuth Setup (Auth0)

### 1. Create an Auth0 account and application

1. Sign up at [Auth0](https://auth0.com)
2. Create a new **Application** → **Single Page Application**
3. Note your **Domain** and **Client ID**

### 2. Configure Auth0 URLs

In your Auth0 application settings, add:

| Setting | Value |
|---------|-------|
| **Allowed Callback URLs** | `http://localhost:5173`, `https://your-domain.com` (production) |
| **Allowed Logout URLs** | `http://localhost:5173`, `https://your-domain.com` |
| **Allowed Web Origins** | `http://localhost:5173`, `https://your-domain.com` |

### 3. Environment variables

Create `.env` in the `goober-ui` directory (or copy from `.env.example`):

```env
# Goober API base URL (required for production builds)
VITE_API_URL=http://localhost:8080

# Auth0 – required for OAuth; omit both to run in dev mode
VITE_AUTH0_DOMAIN=your-tenant.auth0.com
VITE_AUTH0_CLIENT_ID=your-client-id

# Optional: API audience (for protecting backend with JWT validation)
# VITE_AUTH0_AUDIENCE=https://your-api.com
```

### 4. Run the app

```bash
npm run dev
# or
npm run build && npm run preview
```

## Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `VITE_API_URL` | Goober API base URL | Empty (uses Vite proxy to `localhost:8080` in dev) |
| `VITE_AUTH0_DOMAIN` | Auth0 tenant domain (e.g. `tenant.auth0.com`) | – |
| `VITE_AUTH0_CLIENT_ID` | Auth0 application client ID | – |
| `VITE_AUTH0_AUDIENCE` | Optional API identifier for access tokens | – |

**Note:** If both `VITE_AUTH0_DOMAIN` and `VITE_AUTH0_CLIENT_ID` are unset, the app runs in dev mode with no login.

## Scripts

| Command | Description |
|--------|-------------|
| `npm run dev` | Start Vite dev server (http://localhost:5173) |
| `npm run build` | Production build to `dist/` |
| `npm run preview` | Serve production build locally |

## CORS

The Goober service allows requests from `http://localhost:5173` and `http://localhost:3000`. For other origins, configure CORS in the Goober service.
