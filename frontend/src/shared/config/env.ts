export const env = {
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL ?? '/api',
  keycloakUrl: import.meta.env.VITE_KEYCLOAK_URL ?? 'http://localhost:8180',
  keycloakRealm: import.meta.env.VITE_KEYCLOAK_REALM ?? 'seatnova',
  keycloakClientId: import.meta.env.VITE_KEYCLOAK_CLIENT_ID ?? 'seatnova-web',
} as const
