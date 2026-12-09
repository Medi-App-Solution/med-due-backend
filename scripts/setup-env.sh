#!/usr/bin/env bash
set -euo pipefail

env_file="${ENV_FILE:-.env}"
example_file="${EXAMPLE_FILE:-.env.example}"
command="${1:-init}"

required_keys=(
  DB_HOST
  DB_PORT
  DB_NAME
  DB_USER
  DB_PASSWORD
  SPRING_FLYWAY_USER
  SPRING_FLYWAY_PASSWORD
  JWT_SECRET
)

die() {
  printf 'error: %s\n' "$*" >&2
  exit 1
}

usage() {
  printf 'usage: %s [init|check]\n' "${0##*/}" >&2
  printf '  init   create %s with generated secrets when missing (default)\n' "$env_file" >&2
  printf '  check  verify that %s exists and has no empty or placeholder values\n' "$env_file" >&2
}

get_value() {
  local key="$1"
  awk -F= -v key="$key" '$1 == key { sub(/^[^=]*=/, ""); value = $0 } END { print value }' "$env_file"
}

is_placeholder() {
  case "$1" in
    "" | *change-me* | *'<'* | *'>'*) return 0 ;;
    *) return 1 ;;
  esac
}

check_env() {
  [[ -f "$env_file" ]] || die "$env_file not found. Run ./scripts/setup-env.sh first."

  local missing=()
  local placeholders=()
  local key value
  for key in "${required_keys[@]}"; do
    value="$(get_value "$key")"
    if [[ -z "$value" ]]; then
      missing+=("$key")
    elif is_placeholder "$value"; then
      placeholders+=("$key")
    fi
  done

  ((${#missing[@]} == 0)) || die "missing in $env_file: ${missing[*]}"
  ((${#placeholders[@]} == 0)) || die "placeholder values still set in $env_file: ${placeholders[*]}"
  printf '%s is valid.\n' "$env_file"
}

init_env() {
  if [[ -f "$env_file" ]]; then
    check_env
    return
  fi

  [[ -f "$example_file" ]] || die "$example_file not found."
  command -v openssl >/dev/null 2>&1 || die "openssl is required to generate secrets."

  local app_password owner_password jwt_secret
  app_password="$(openssl rand -hex 24)"
  owner_password="$(openssl rand -hex 24)"
  jwt_secret="$(openssl rand -hex 32)"
  umask 077
  sed \
    -e "s|^DB_PASSWORD=.*|DB_PASSWORD=$app_password|" \
    -e "s|^SPRING_FLYWAY_PASSWORD=.*|SPRING_FLYWAY_PASSWORD=$owner_password|" \
    -e "s|^JWT_SECRET=.*|JWT_SECRET=$jwt_secret|" \
    "$example_file" > "$env_file"
  chmod 600 "$env_file"

  check_env
  printf 'Wrote %s with generated secrets. Keep it secret.\n' "$env_file"
}

case "$command" in
  init) init_env ;;
  check) check_env ;;
  -h | --help | help) usage ;;
  *) usage; exit 2 ;;
esac
