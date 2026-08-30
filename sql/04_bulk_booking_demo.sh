#!/usr/bin/env bash
# ============================================================================
# Manual demo: 100 seats, 100 passengers, all booking at once - via the real
# running app's HTTP API, not JUnit.
# ============================================================================
# Prerequisites:
#   1. Postgres running, schema + mock data loaded:
#        psql -d booking_db -f sql/01_schema.sql
#        psql -d booking_db -f sql/02_mock_data.sql
#   2. The app running in another terminal:
#        mvn spring-boot:run
#
# This fires 100 POST /api/bookings requests in parallel (one per seat on
# trip 5 / AI-909, seat ids discovered dynamically below), then reports how
# many succeeded (201) vs failed, mirroring
# ConcurrentBookingIT#allHundredThreadsSucceedWhenBookingHundredDistinctSeatsConcurrently
# but over the network instead of in-process threads.
#
# Usage:
#   chmod +x sql/04_bulk_booking_demo.sh
#   ./sql/04_bulk_booking_demo.sh
# ============================================================================

set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TRIP_ID="${TRIP_ID:-5}"

echo "Fetching available seats for trip ${TRIP_ID}..."
SEAT_IDS=$(curl -s "${BASE_URL}/api/trips/${TRIP_ID}/seats?availableOnly=true" \
  | python3 -c "import sys, json; print('\n'.join(str(s['seatId']) for s in json.load(sys.stdin)))")

SEAT_COUNT=$(echo "${SEAT_IDS}" | grep -c . || true)
echo "Found ${SEAT_COUNT} available seats. Firing concurrent booking requests..."

TMP_DIR=$(mktemp -d)
trap 'rm -rf "${TMP_DIR}"' EXIT

i=0
for seat_id in ${SEAT_IDS}; do
  i=$((i + 1))
  (
    curl -s -o "${TMP_DIR}/result_${i}.json" -w "%{http_code}" \
      -X POST "${BASE_URL}/api/bookings" \
      -H 'Content-Type: application/json' \
      -d "{\"seatId\":${seat_id},\"passengerName\":\"Passenger ${i}\",\"passengerEmail\":\"passenger${i}@example.com\"}" \
      > "${TMP_DIR}/status_${i}.txt"
  ) &
done

wait

SUCCESS=0
FAILED=0
for status_file in "${TMP_DIR}"/status_*.txt; do
  status=$(cat "${status_file}")
  if [ "${status}" = "201" ]; then
    SUCCESS=$((SUCCESS + 1))
  else
    FAILED=$((FAILED + 1))
  fi
done

echo "============================================================"
echo " Requests sent:      ${SEAT_COUNT}"
echo " Successful (201):   ${SUCCESS}"
echo " Failed/other:       ${FAILED}"
echo "============================================================"

if [ "${FAILED}" -gt 0 ]; then
  echo "Non-201 responses (first 5):"
  grep -L "^201$" "${TMP_DIR}"/status_*.txt | head -5 | while read -r f; do
    idx=$(basename "${f}" | sed 's/status_//;s/.txt//')
    echo "  request ${idx} -> status $(cat "${f}"): $(cat "${TMP_DIR}/result_${idx}.json")"
  done
fi

echo
echo "Verify in Postgres:"
echo "  psql -d booking_db -c \"SELECT count(*) FROM seat WHERE trip_id = ${TRIP_ID} AND status = 'BOOKED';\""
echo "  (should equal ${SEAT_COUNT} if all requests succeeded)"
