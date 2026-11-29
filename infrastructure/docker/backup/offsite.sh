#!/bin/sh
# Copy the newest local dump to an rclone remote. Used as a manual drill or
# from a scheduler when the backup sidecar's inline off-site copy is not
# wanted. RCLONE_REMOTE must name a writable remote directory, for example
# `offsite:procureflow/backups`.
set -eu

OUT_DIR="${BACKUP_DIR:-/backups}"
: "${RCLONE_REMOTE:?RCLONE_REMOTE must name an rclone remote directory}"

LATEST="$(ls -t "${OUT_DIR}"/procureflow-*.dump* 2>/dev/null | head -n 1 || true)"
if [ -z "${LATEST}" ]; then
    echo "offsite FAILED: no dump in ${OUT_DIR}" >&2
    exit 1
fi

rclone copyto "${LATEST}" "${RCLONE_REMOTE%/}/$(basename "${LATEST}")"
echo "offsite OK: ${LATEST} -> ${RCLONE_REMOTE}"
