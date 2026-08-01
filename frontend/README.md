# SeatNova Frontend

React and TypeScript customer app for SeatNova, implemented page-by-page from the Cinema Noir reference.

## Local development

1. Start Keycloak and the SeatNova backend. The API gateway must be available at `http://localhost:8080`.
2. Copy `.env.example` to `.env.local` only when overriding the default URLs.
3. Install and run:

```bash
npm install
npm run dev
```

The app runs at `http://localhost:3000`. Vite proxies `/api` to the gateway during development. Keycloak uses Authorization Code with PKCE through the existing `seatnova-web` public client.

## Checks

```bash
npm run typecheck
npm run lint
npm test
npm run build
```

## Module boundaries

- `src/app` or `App.tsx`: providers and routes
- `src/features`: page-owned data, fixtures, and UI
- `src/shared`: authentication, API transport, configuration, and reusable components

Home, Browse Movies, and Movie Details are completed slices. Theatre Selection currently has an explicit placeholder route for the next page module.
# React + TypeScript + Vite

This template provides a minimal setup to get React working in Vite with HMR and some Oxlint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the Oxlint configuration

If you are developing a production application, we recommend enabling type-aware lint rules by installing `oxlint-tsgolint` and editing `.oxlintrc.json`:

```json
{
  "$schema": "./node_modules/oxlint/configuration_schema.json",
  "plugins": ["react", "typescript", "oxc"],
  "options": {
    "typeAware": true
  },
  "rules": {
    "react/rules-of-hooks": "error",
    "react/only-export-components": ["warn", { "allowConstantExport": true }]
  }
}
```

See the [Oxlint rules documentation](https://oxc.rs/docs/guide/usage/linter/rules) for the full list of rules and categories.
