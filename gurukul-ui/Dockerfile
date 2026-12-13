# syntax=docker/dockerfile:1

# ==============================================================================
# Stage 1: Build Vite + React + Tailwind production bundle
# ==============================================================================
FROM node:22-alpine AS builder

WORKDIR /app

COPY gurukul-ui/package.json gurukul-ui/package-lock.json ./
RUN npm ci

COPY gurukul-ui/ ./
RUN npm run build

# ==============================================================================
# Stage 2: Minimal Nginx Runtime Image
# ==============================================================================
FROM nginx:1.27-alpine

ENV KEYCLOAK_PUBLIC_HOST=localhost:8081 \
    NGINX_ENVSUBST_FILTER=KEYCLOAK_PUBLIC_HOST

RUN rm -f /etc/nginx/conf.d/default.conf
COPY gurukul-ui/nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
