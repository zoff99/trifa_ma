#! /bin/sh
#
# run tools/update_emojis.sh inside a docker container,
# so that nothing (python, Pillow, imagequant, ...) needs to be installed on this computer.
#
# usage:
#   tools/update_emojis_docker.sh
#
# optional environment variables:
#   DOCKER               docker command (default: docker), e.g. DOCKER=podman
#   DOCKER_IMAGE         default: python:3.12-slim
#   PILLOW_VERSION       pin Pillow, e.g. PILLOW_VERSION=11.3.0 (default: latest)
#   IMAGEQUANT_VERSION   pin imagequant, e.g. IMAGEQUANT_VERSION=1.1.6 (default: latest)
#   EMOJI_DATA_VERSION   see update_emojis.sh

set -e

_HOME2_=$(dirname "$0")
_HOME_=$(cd "$_HOME2_";pwd)
basedir=$(cd "$_HOME_""/../";pwd)
emojidir="$basedir""/android-refimpl-app/app/src/main/assets/emoji"

DOCKER="${DOCKER:-docker}"
DOCKER_IMAGE="${DOCKER_IMAGE:-python:3.12-slim}"

pillow_pkg="pillow"
if [ "$PILLOW_VERSION""x" != "x" ]; then
    pillow_pkg="pillow==""$PILLOW_VERSION"
fi
imagequant_pkg="imagequant"
if [ "$IMAGEQUANT_VERSION""x" != "x" ]; then
    imagequant_pkg="imagequant==""$IMAGEQUANT_VERSION"
fi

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
    -e PILLOW_PKG="$pillow_pkg" \
    -e IMAGEQUANT_PKG="$imagequant_pkg" \
    -e EMOJI_DATA_VERSION \
    -v "$_HOME_":/work/tools:ro \
    -v "$emojidir":/work/android-refimpl-app/app/src/main/assets/emoji \
    -w /work \
    "$DOCKER_IMAGE" \
    sh -c 'pip install --quiet --target /tmp/pydeps "$PILLOW_PKG" "$IMAGEQUANT_PKG" && sh tools/update_emojis.sh'
