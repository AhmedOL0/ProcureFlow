# Production-shape TLS edge (nginx + openssl for first-boot snakeoil).
# Listens on 8443 as the unprivileged nginx user; compose maps the public
# port. The pid lives in /tmp so the master never needs root.
FROM nginx:1.31-alpine@sha256:7fc0fb4af7bf006aeb31aea88069976060f8f0a0a86b667126742cc17f4e31ae
RUN apk add --no-cache openssl \
  && sed -i 's|/run/nginx.pid|/tmp/nginx.pid|' /etc/nginx/nginx.conf \
  && mkdir -p /tls \
  && chown -R nginx:nginx /tls /var/cache/nginx /var/log/nginx /etc/nginx/conf.d
COPY edge.conf /etc/nginx/conf.d/default.conf
COPY entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh
USER nginx
EXPOSE 8443
ENTRYPOINT ["/entrypoint.sh"]
