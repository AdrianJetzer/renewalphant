# Image des Frontends: das statische Bundle hinter einem kleinen Caddy.
# Gebaut mit dem Repo als Kontext, weil der Typ-Client aus api/openapi.yaml entsteht: docker build -f frontend/Dockerfile .
FROM node:24.22.2-alpine AS bau
WORKDIR /quelle/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY api/ /quelle/api/
COPY frontend/ ./
RUN npm run generate && npm run build

FROM caddy:2.11.9-alpine
COPY frontend/Caddyfile /etc/caddy/Caddyfile
COPY --from=bau /quelle/frontend/dist /srv
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s --retries=3 CMD wget -q --spider http://127.0.0.1/ || exit 1
