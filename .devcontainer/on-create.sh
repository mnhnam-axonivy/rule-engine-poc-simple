#!/usr/bin/env bash
set -euo pipefail

# The rules projects, built once with the engine of the container. The Portal is built on its own, see README.md.
mvn clean package --batch-mode \
  -pl '!portal,!portal-components' \
  -Dmaven.test.skip=true \
  -Divy.script.validation.skip=true \
  -Divy.engine.directory=/usr/lib/axonivy-engine
