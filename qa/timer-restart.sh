#!/usr/bin/env bash
# T27. Restore the timer in the listener before Home in a new JVM, without keeping any Activity or process state.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p app/build
export LUMA_TIMER_DIR
LUMA_TIMER_DIR="$(mktemp -d "$PWD/app/build/timer-test.XXXXXXXX")"
trap 'rm -rf -- "$LUMA_TIMER_DIR"' EXIT
for test in CapsuleWindowTest.writeForColdStart CapsuleWindowTest.listenerCanRestoreOnlyTheCurrentRunningTimerBeforeHome
do
    ./gradlew "$@" --no-build-cache :app:testDebugUnitTest --rerun --tests "pl.hibanax.luma.$test"
done
test -s "$LUMA_TIMER_DIR/layout.json"
writer=$(cat "$LUMA_TIMER_DIR/writer.pid")
reader=$(cat "$LUMA_TIMER_DIR/reader.pid")
test "$writer" != "$reader"
echo "T27 OK • Zapis w procesie $writer, ponowny start w procesie $reader"
