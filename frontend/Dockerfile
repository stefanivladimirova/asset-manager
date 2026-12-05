# ── Stage 1: build ────────────────────────────────────────────────────────────
FROM node:20-alpine AS build
WORKDIR /app

# API base URL — provided at build time by docker-compose or CI/CD
ARG API
ENV VITE_API_BASE_URL=${API}

COPY package*.json ./
RUN npm ci

COPY . .
RUN npm run build

# ── Stage 2: serve with Nginx ─────────────────────────────────────────────────
FROM nginx:1.27-alpine

ARG API
ENV API=${API}

COPY --from=build /app/dist /usr/share/nginx/html
# Store as template; envsubst fills ${API} at container start
COPY nginx.conf /etc/nginx/templates/default.conf.template

EXPOSE 80/tcp
