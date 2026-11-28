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

RUN rm -f /etc/nginx/conf.d/default.conf
COPY gurukul-ui/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
