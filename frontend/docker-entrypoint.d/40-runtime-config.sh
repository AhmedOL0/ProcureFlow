#!/bin/sh
# Write the deployment API base before nginx starts. The image ships an
# empty /assets/config.json; a missing API_URL keeps the compiled default.
set -eu

if [ -n "${API_URL:-}" ]; then
  escaped=$(printf '%s' "$API_URL" | sed 's/\\/\\\\/g; s/"/\\"/g')
  printf '{"apiUrl":"%s"}\n' "$escaped" > /usr/share/nginx/html/assets/config.json
fi
