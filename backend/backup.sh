#!/usr/bin/env bash
# Daily database backup. Add to cron:  0 3 * * * /path/to/backup.sh
set -euo pipefail
cd "$(dirname "$0")"
set -a; . ./.env; set +a
mkdir -p backups
pg_dump "$DATABASE_URL" | gzip > "backups/gcp-$(date +%F).sql.gz"
find backups -name 'gcp-*.sql.gz' -mtime +14 -delete
# Also back up the uploads/ folder (payment proofs) and copy both OFF the server.
tar czf "backups/uploads-$(date +%F).tar.gz" uploads 2>/dev/null || true
