#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
KLIB="$(dirname "$(readlink -f "$(command -v kotlinc)")")/../lib"
B=app/src/main/java/com/example/data/remote
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
kotlinc "$B/CatalogModels.kt" "$B/BookCatalog.kt" tools/smoke/catalog/{Android,Json,Api,Main}.kt -nowarn -cp "$KLIB/kotlinx-coroutines-core-jvm.jar" -include-runtime -d "$TMP/catalog.jar"
java -cp "$TMP/catalog.jar:$KLIB/kotlinx-coroutines-core-jvm.jar" com.example.data.remote.MainKt
