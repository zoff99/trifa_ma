#! /bin/sh
#
# run tools/update_emojis.sh inside a docker container,
# so that nothing (python, Pillow, imagequant, zopfli, ...) needs to be installed on this computer.
#
# usage:
#   tools/update_emojis_docker.sh
#
# optional environment variables:
#   DOCKER               docker command (default: docker), e.g. DOCKER=podman
#   DOCKER_IMAGE         default: python:3.12-slim
#   PILLOW_VERSION       default: 13.0.0
#   IMAGEQUANT_VERSION   default: 1.1.6
#   ZOPFLI_VERSION       default: 0.4.3
#   EMOJI_DATA_VERSION   see update_emojis.sh

set -e

_HOME2_=$(dirname "$0")
_HOME_=$(cd "$_HOME2_";pwd)
basedir=$(cd "$_HOME_""/../";pwd)
emojidir="$basedir""/android-refimpl-app/app/src/main/assets/emoji"

DOCKER="${DOCKER:-docker}"
DOCKER_IMAGE="${DOCKER_IMAGE:-python:3.12-slim}"

# HINT: fixed versions, so that the same emojis always give exactly the same files.
#       with other versions all pictures can change a little
PILLOW_VERSION="${PILLOW_VERSION:-13.0.0}"
IMAGEQUANT_VERSION="${IMAGEQUANT_VERSION:-1.1.6}"
ZOPFLI_VERSION="${ZOPFLI_VERSION:-0.4.3}"

command -v "$DOCKER" >/dev/null 2>&1 || {
    echo "ERROR: ""$DOCKER"" not found"
    exit 1
}

mkdir -p "$emojidir"

# only tools/ (read only) and the emoji directory are visible inside the container.
# the container runs as the current user, so the updated files are not owned by root.
"$DOCKER" run --rm \
    --user "$(id -u)":"$(id -g)" \
    -e HOME=/tmp \
    -e PYTHONPATH=/tmp/pydeps \
    -e PIP_DISABLE_PIP_VERSION_CHECK=1 \
    -e PILLOW_PKG="pillow==""$PILLOW_VERSION" \
    -e IMAGEQUANT_PKG="imagequant==""$IMAGEQUANT_VERSION" \
    -e ZOPFLI_PKG="zopfli==""$ZOPFLI_VERSION" \
    -e EMOJI_DATA_VERSION \
    -v "$_HOME_":/work/tools:ro \
    -v "$emojidir":/work/android-refimpl-app/app/src/main/assets/emoji \
    -w /work \
    "$DOCKER_IMAGE" \
    sh -c 'pip install --quiet --target /tmp/pydeps "$PILLOW_PKG" "$IMAGEQUANT_PKG" "$ZOPFLI_PKG" && sh tools/update_emojis.sh'
