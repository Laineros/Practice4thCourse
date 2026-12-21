#!/usr/bin/env bash
# Start one short-lived runner on Docker Desktop for a reviewed main deployment.
set -euo pipefail

cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1
docker build -t practice4-runner:local .

read -rsp 'GitHub runner registration token: ' registration_token
registration_token=${registration_token%$'\r'}
echo
if [[ -z "$registration_token" ]]; then
    echo "Missing registration token." >&2
    exit 1
fi

# Feed the token via stdin to avoid exposing it in Docker metadata or shell history.
printf '%s\n' "$registration_token" | docker run --rm -i \
    --name practice4-training-runner \
    --network host --group-add 0 \
    -v /var/run/docker.sock:/var/run/docker.sock \
    -v practice4-stand-state:/home/runner/_work/Practice4thCourse/.support-training \
    practice4-runner:local bash -ec '
        read -r token
        ./config.sh --unattended --ephemeral \
          --url https://github.com/Laineros/Practice4thCourse \
          --name "practice-$(hostname)" --labels support-stand --token "$token"
        unset token
        exec ./run.sh
    '
