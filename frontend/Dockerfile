# syntax=docker/dockerfile:1

# ---------- Etapa 1: build do Angular ----------
FROM node:24-alpine AS build
WORKDIR /app
ENV NG_CLI_ANALYTICS=false \
    CI=true

# Instala dependências primeiro para aproveitar o cache de camadas
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
RUN npx ng build --configuration production

# ---------- Etapa 2: nginx sem root servindo os arquivos estáticos ----------
FROM nginxinc/nginx-unprivileged:1.31-alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/rabbitmq-lab-frontend/browser /usr/share/nginx/html

# A imagem nginx-unprivileged já roda como o usuário "nginx" (uid 101)
USER 101
EXPOSE 25000

HEALTHCHECK --interval=15s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:25000/ || exit 1
