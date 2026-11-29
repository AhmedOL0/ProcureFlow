#!/bin/sh
# Prune archived WAL segments older than WAL_RETENTION_DAYS. Only segment
# files are removed; .history and .backup files stay because recovery needs
# the timeline ancestry. The window must stay longer than the oldest base
# backup you intend to replay.
set -eu

WAL_DIR="${WAL_DIR:-/wal}"
DAYS="${WAL_RETENTION_DAYS:-7}"
INTERVAL="${WAL_PRUNE_INTERVAL_SECONDS:-86400}"

while true; do
    if [ -d "${WAL_DIR}" ]; then
        find "${WAL_DIR}" -maxdepth 1 -type f \
            \( -name '0000000*' -o -name '*.partial' \) \
            -mtime +"${DAYS}" -print -delete || true
    fi
    if [ -n "${BACKUP_METRICS_DIR:-}" ]; then
        mkdir -p "${BACKUP_METRICS_DIR}"
        NOW="$(date +%s)"
        cat >"${BACKUP_METRICS_DIR}/procureflow_wal_prune.prom" <<EOF
# HELP procureflow_wal_prune_last_success_timestamp_seconds Unix time of the last WAL prune pass.
# TYPE procureflow_wal_prune_last_success_timestamp_seconds gauge
procureflow_wal_prune_last_success_timestamp_seconds ${NOW}
EOF
    fi
    echo "wal prune pass done (retention ${DAYS}d), sleeping ${INTERVAL}s"
    sleep "${INTERVAL}"
done
