# Backup image: stock postgres:16-alpine (pg_dump always matches the
# server), GnuPG for authenticated AES-256 dumps and rclone for off-host
# copies. Runs as the postgres user; named volumes inherit these owners.
FROM postgres:16-alpine@sha256:f2f98726820d0342055351c6e9d36e705f5bfffb3dd53ff556325114b08afb6d
RUN apk add --no-cache gnupg rclone \
  && mkdir -p /backups /metrics \
  && chown -R postgres:postgres /backups /metrics
USER postgres
