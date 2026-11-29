#!/bin/sh
# ProcureFlow database backup: one pg_dump (custom format) per run into
# /backups, optional authenticated encryption, optional off-host copy, then
# prune to BACKUP_RETENTION newest dumps.
# Runs inside the backup image, so pg_dump always matches the server version.
# Connection comes from PGHOST/PGPORT/PGDATABASE/PGUSER/PGPASSWORD.
# Usage: backup.sh once | loop.
set -eu

OUT_DIR="${BACKUP_DIR:-/backups}"
RETENTION="${BACKUP_RETENTION:-7}"
STAMP="$(date -u +%Y%m%d-%H%M%S)"
FILE="${OUT_DIR}/procureflow-${STAMP}.dump"

mkdir -p "${OUT_DIR}"

pg_dump -Fc -f "${FILE}"
SIZE="$(wc -c <"${FILE}")"
# An empty catalogue still produces a few hundred bytes; below 100 means
# pg_dump wrote an error page or nothing usable.
if [ "${SIZE}" -lt 100 ]; then
    echo "backup FAILED: dump suspiciously small (${SIZE} bytes): ${FILE}" >&2
    rm -f "${FILE}"
    exit 1
fi

# Optional authenticated encryption-at-rest. GnuPG symmetric mode uses
# AES-256 with an MDC integrity tag, so tampering fails the decrypt instead
# of returning modified bytes. The plaintext dump never survives the run.
if [ -n "${BACKUP_ENCRYPT_KEY_FILE:-}" ]; then
    BACKUP_ENCRYPT_KEY="$(cat "${BACKUP_ENCRYPT_KEY_FILE}")"
fi
if [ -n "${BACKUP_ENCRYPT_KEY:-}" ]; then
    command -v gpg >/dev/null 2>&1 || {
        echo "backup FAILED: BACKUP_ENCRYPT_KEY is set but gpg is missing" >&2
        rm -f "${FILE}"
        exit 1
    }
    printf '%s' "${BACKUP_ENCRYPT_KEY}" | gpg --batch --yes --quiet \
        --pinentry-mode loopback --passphrase-fd 0 \
        --symmetric --cipher-algo AES256 \
        -o "${FILE}.gpg" "${FILE}"
    rm -f "${FILE}"
    FILE="${FILE}.gpg"
    SIZE="$(wc -c <"${FILE}")"
fi

# Optional off-host copy (rclone remote, e.g. remote:procureflow/backups).
if [ -n "${RCLONE_REMOTE:-}" ]; then
    command -v rclone >/dev/null 2>&1 || {
        echo "backup FAILED: RCLONE_REMOTE is set but rclone is missing" >&2
        exit 1
    }
    rclone copyto "${FILE}" "${RCLONE_REMOTE%/}/$(basename "${FILE}")"
    echo "offsite OK: ${RCLONE_REMOTE}"
fi

# Prune oldest beyond retention (newest N survive; never delete the
# just-written file). The glob covers plaintext and encrypted dumps.
KEPT=0
for dump in $(ls -t "${OUT_DIR}"/procureflow-*.dump* 2>/dev/null); do
    KEPT=$((KEPT + 1))
    if [ "${KEPT}" -gt "${RETENTION}" ] && [ "${dump}" != "${FILE}" ]; then
        rm -f "${dump}"
    fi
done

# Textfile metric for node-exporter / Prometheus (BackupMissed alert).
if [ -n "${BACKUP_METRICS_DIR:-}" ]; then
    mkdir -p "${BACKUP_METRICS_DIR}"
    NOW="$(date +%s)"
    cat >"${BACKUP_METRICS_DIR}/procureflow_backup.prom" <<EOF
# HELP procureflow_backup_last_success_timestamp_seconds Unix time of the last successful dump.
# TYPE procureflow_backup_last_success_timestamp_seconds gauge
procureflow_backup_last_success_timestamp_seconds ${NOW}
# HELP procureflow_backup_last_size_bytes Size of the last dump on disk.
# TYPE procureflow_backup_last_size_bytes gauge
procureflow_backup_last_size_bytes ${SIZE}
EOF
fi

echo "backup OK: ${FILE} (${SIZE} bytes, retention ${RETENTION})"

if [ "${1:-once}" = "loop" ]; then
    INTERVAL="${BACKUP_INTERVAL_SECONDS:-86400}"
    echo "backup sidecar sleeping ${INTERVAL}s until the next dump"
    while true; do
        sleep "${INTERVAL}"
        "$0" once
    done
fi
