#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
KOTLIN_BIN="$(command -v kotlinc)"
KLIB="$(dirname "$(readlink -f "$KOTLIN_BIN")")/../lib"
B=app/src/main/java/com/example
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
kotlinc "$B/data/local/ReadingHistory.kt" "$B/data/local/ReadingInsights.kt" "$B/data/model/PetModels.kt" "$B/data/model/PetXpLedger.kt" tools/smoke/ModelSmoke.kt -include-runtime -d "$TMP/model.jar"
java -jar "$TMP/model.jar"
kotlinc tools/smoke/repository/*.kt "$B/data/local/CloudDocument.kt" "$B/data/local/BookEntity.kt" "$B/data/local/ReadingHistory.kt" "$B/data/model/BookStatus.kt" "$B/data/model/BookDetails.kt" "$B/data/model/PetModels.kt" "$B/data/model/PetXpLedger.kt" "$B/data/model/CloudRecordMerge.kt" "$B/data/repository/BooknestRepository.kt" -cp "$KLIB/kotlinx-coroutines-core-jvm.jar" -include-runtime -d "$TMP/repo.jar"
java -cp "$TMP/repo.jar:$KLIB/kotlinx-coroutines-core-jvm.jar" MainKt
kotlinc tools/smoke/CloudMergeSmoke.kt -cp "$TMP/repo.jar" -d "$TMP/merge.jar"
java -cp "$TMP/merge.jar:$TMP/repo.jar" CloudMergeSmokeKt
kotlinc tools/smoke/ParseKotlin.kt -cp "$KLIB/kotlin-compiler.jar" -d "$TMP/parser.jar"
kotlin -cp "$TMP/parser.jar:$KLIB/kotlin-compiler.jar" ParseKotlinKt app

kotlinc "$B/data/model/PetModels.kt" "$B/ui/theme/PaletteTones.kt" tools/smoke/ThemeSmoke.kt -include-runtime -d "$TMP/theme.jar"
java -jar "$TMP/theme.jar"
