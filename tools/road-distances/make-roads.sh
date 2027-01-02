#!/usr/bin/env bash
# Makes car/src/main/assets/roads.json. README.md in this folder tells how and when.
set -euo pipefail

image=ghcr.io/project-osrm/osrm-backend:v26.11.0-debian
source=https://download.geofabrik.de/europe/denmark-latest.osm.pbf
here=$(cd "$(dirname "$0")" && pwd)
work=${1:?"Usage: make-roads.sh <folder for about 3 GB of temporary files>"}
mkdir -p "$work"
work=$(cd "$work" && pwd)

osrm() {
  docker run --rm --user "$(id -u):$(id -g)" --volume "$work:/data" "$image" "$@"
}

if [[ ! -f $work/denmark-latest.osm.pbf ]]; then
  curl --silent --show-error --fail --location --output "$work/download" "$source"
  mv "$work/download" "$work/denmark-latest.osm.pbf"
fi
if [[ ! -f $work/denmark-latest.osrm.cell_metrics ]]; then
  osrm osrm-extract --profile /opt/car.lua /data/denmark-latest.osm.pbf
  osrm osrm-partition /data/denmark-latest.osrm
  osrm osrm-customize /data/denmark-latest.osrm
fi

server=$(docker run --detach --rm --volume "$work:/data:ro" --publish 127.0.0.1::5000 "$image" \
  osrm-routed --algorithm mld --max-table-size 1000 /data/denmark-latest.osrm)
trap 'docker stop "$server" >/dev/null' EXIT

python3 "$here/make_roads.py" \
  --server "$(docker port "$server" 5000/tcp)" \
  --date "$(date --utc --reference="$work/denmark-latest.osm.pbf" +%F)" \
  --output "$here/../../car/src/main/assets/roads.json"
