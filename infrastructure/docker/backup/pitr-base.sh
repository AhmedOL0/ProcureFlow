#!/bin/sh
# Physical base backup for point-in-time recovery: pg_basebackup (tar+gzip,
# WAL streaming) into /backups/base-<stamp>/, pruned to BACKUP_RETENTION
# newest bases. Pair with the WAL archive on /wal (prod postgres
# archive_command) - restore = latest base + WAL replay to any point.
# Connection from PGHOST/PGPORT/PGUSER/PGPASSWORD (superuser for replication).
# Usage: pitr-base.sh once.
set -eu

OUT_DIR="${BACKUP_DIR:-/backups}"
RETENTION="${BACKUP_RETENTION:-7}"
STAMP="$(date -u +%Y%m%d-%H%M%S)"
DEST="${OUT_DIR}/base-${STAMP}"

mkdir -p "${DEST}"

pg_basebackup -h "${PGHOST}" -p "${PGPORT:-5432}" -U "${PGUSER}" \
    -D "${DEST}" -Ft -z -P -X stream
echo "base backup OK: ${DEST} ($(du -sh "${DEST}" | cut -f1))"

# Optional off-host copy of the base directory.
if [ -n "${RCLONE_REMOTE:-}" ]; then
    command -v rclone >/dev/null 2>&1 || {
        echo "pitr FAILED: RCLONE_REMOTE is set but rclone is missing" >&2
        exit 1
    }
    rclone copy "${DEST}" "${RCLONE_REMOTE%/}/$(basename "${DEST}")"
    echo "offsite base OK: ${RCLONE_REMOTE}"
fi

# Textfile metric for the PitrBaseMissed alert.
if [ -n "${BACKUP_METRICS_DIR:-}" ]; then
    mkdir -p "${BACKUP_METRICS_DIR}"
    NOW="$(date +%s)"
    cat >"${BACKUP_METRICS_DIR}/procureflow_pitr_base.prom" <<EOF
# HELP procureflow_pitr_base_last_success_timestamp_seconds Unix time of the last successful base backup.
# TYPE procureflow_pitr_base_last_success_timestamp_seconds gauge
procureflow_pitr_base_last_success_timestamp_seconds ${NOW}
EOF
fi

# Prune oldest bases beyond retention, never the just-written one.
KEPT=0
for base in $(ls -dt "${OUT_DIR}"/base-* 2>/dev/null); do
    KEPT=$((KEPT + 1))
    if [ "${KEPT}" -gt "${RETENTION}" ] && [ "${base}" != "${DEST}" ]; then
        rm -rf "${base}"
    fi
done
