#!/usr/bin/env bash
# T20. Replay the saved layout in a new JVM, without keeping any Activity or process state.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p app/build
export LUMA_RESTART_DIR
LUMA_RESTART_DIR="$(mktemp -d "$PWD/app/build/gesture-test.XXXXXXXX")"
trap 'rm -rf -- "$LUMA_RESTART_DIR"' EXIT
for test in HomeTest.widgetSwipesAndResizeDoNotInvokeTheirTapActions WidgetRestartTest.freshHomeRestoresWidgetsWithoutOpeningAnything
do
    ./gradlew "$@" --no-build-cache :app:testDebugUnitTest --rerun --tests "pl.hibanax.luma.$test"
done
test -s "$LUMA_RESTART_DIR/layout.json"
writer=$(cat "$LUMA_RESTART_DIR/writer.pid")
reader=$(cat "$LUMA_RESTART_DIR/reader.pid")
test "$writer" != "$reader"
echo "T20 OK • Zapis w procesie $writer, ponowny start w procesie $reader"
