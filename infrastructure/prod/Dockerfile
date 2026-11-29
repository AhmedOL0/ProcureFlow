# Production-shape TLS edge (nginx + openssl for first-boot snakeoil).
# Listens on 8443 as the unprivileged nginx user; compose maps the public
# port. The pid lives in /tmp so the master never needs root.
FROM nginx:1.27-alpine@sha256:65645c7bb6a0661892a8b03b89d0743208a18dd2f3f17a54ef4b76fb8e2f2a10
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
