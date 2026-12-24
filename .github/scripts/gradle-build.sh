#!/usr/bin/env bash
set -euo pipefail

# Запускаем wrapper из текущего каталога, в том числе для отдельных legacy-сборок.
log=$(mktemp)
trap 'rm -f "$log"' EXIT

for attempt in 1 2 3; do
  if ./gradlew "$@" --no-daemon 2>&1 | tee "$log"; then
    exit 0
  else
    status=$?
  fi

  # Повторяем только временные ошибки загрузки зависимостей.
  if (( attempt == 3 )) || ! grep -Eq 'Received status code (429|50[0234]) from server|^ *[>] (Read|Connect) timed out' "$log"; then
    exit "$status"
  fi
  delay=$((30 * attempt))
  echo "::warning::Gradle download failed. Retrying in ${delay}s (attempt $((attempt + 1))/3)."
  sleep "$delay"
done
