#!/usr/bin/env bash
set -e
TYPE="${1:-patch}"
FILE="$(dirname "$0")/version.properties"
source "$FILE"
case "$TYPE" in
  major) VERSION_MAJOR=$((VERSION_MAJOR+1)); VERSION_MINOR=0; VERSION_PATCH=0 ;;
  minor) VERSION_MINOR=$((VERSION_MINOR+1)); VERSION_PATCH=0 ;;
  patch) VERSION_PATCH=$((VERSION_PATCH+1)) ;;
  *) echo "Use: major|minor|patch"; exit 1 ;;
esac
cat << VEOF > "$FILE"
VERSION_MAJOR=$VERSION_MAJOR
VERSION_MINOR=$VERSION_MINOR
VERSION_PATCH=$VERSION_PATCH
VEOF
echo "${VERSION_MAJOR}.${VERSION_MINOR}.${VERSION_PATCH}"
