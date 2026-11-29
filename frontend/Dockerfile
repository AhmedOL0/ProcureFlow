# ProcureFlow frontend — production image (Angular build + nginx SPA server).
FROM node:26-alpine@sha256:6bd9ab43c0ec0190ca7b2d193906cb8b7edf6e7f4afa43ddeccd6452710bffb5 AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . ./
# The API base is baked as a fallback and rewritten per deployment by the
# entrypoint (API_URL -> /assets/config.json). The same ARG feeds the nginx
# CSP connect-src, so a cross-origin API stays reachable.
ARG ANGULAR_API_URL=http://localhost:8080
RUN sed -i "s|http://localhost:8080|${ANGULAR_API_URL}|g" src/environments/environment.ts \
  && sed -i "s|__ANGULAR_API_URL__|${ANGULAR_API_URL}|g" nginx.conf \
  && npm run build

FROM nginx:stable-alpine@sha256:8eb04fe3b385090e9aa02961f77398ad09b6bf33ab07f6669a5bb7acce22c0d3
COPY --from=build /app/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
COPY docker-entrypoint.d/40-runtime-config.sh /docker-entrypoint.d/40-runtime-config.sh
# Run as the unprivileged nginx user: own the cache, pid, log and content
# paths it must write at runtime (config itself stays root-owned).
RUN mkdir -p /var/cache/nginx /var/log/nginx \
  && chmod +x /docker-entrypoint.d/40-runtime-config.sh \
  && chown -R nginx:nginx /var/cache/nginx /var/log/nginx \
    /usr/share/nginx/html /etc/nginx/conf.d \
  && sed -i 's|/run/nginx.pid|/var/cache/nginx/nginx.pid|' /etc/nginx/nginx.conf
USER nginx
EXPOSE 8080
