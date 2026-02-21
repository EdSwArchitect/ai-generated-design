import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Auth0Provider } from '@auth0/auth0-react'
import { AppWithAuth, AppDev } from './App.jsx'
import './index.css'

const domain = import.meta.env.VITE_AUTH0_DOMAIN
const clientId = import.meta.env.VITE_AUTH0_CLIENT_ID
const audience = import.meta.env.VITE_AUTH0_AUDIENCE
const hasAuthConfig = domain && clientId

const root = createRoot(document.getElementById('root'))

if (hasAuthConfig) {
  root.render(
    <StrictMode>
      <Auth0Provider
        domain={domain}
        clientId={clientId}
        authorizationParams={{
          redirect_uri: window.location.origin,
          ...(audience && { audience }),
        }}
      >
        <AppWithAuth />
      </Auth0Provider>
    </StrictMode>,
  )
} else {
  root.render(
    <StrictMode>
      <AppDev />
    </StrictMode>,
  )
}
