#!/bin/sh
# Offline core acceptance suite for macOS/Linux. Requires an existing JDK 17.
set -eu
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then
    JAVAC="$JAVA_HOME/bin/javac"; JAVA="$JAVA_HOME/bin/java"
else
    JAVAC=javac; JAVA=java
fi
OUT=build/core-tests
SRC=app/src/main/java/jp/skydive/signaltower
mkdir -p "$OUT"
"$JAVAC" -encoding UTF-8 --release 8 -d "$OUT" \
    "$SRC/Detector.java" "$SRC/MailMessage.java" "$SRC/FrameFeatures.java" \
    "$SRC/DashboardPage.java" "$SRC/SetupGuide.java" "$SRC/LampLocator.java" \
    "$SRC/RegionEditor.java" "$SRC/NotificationCondition.java" "$SRC/RecipientDirectory.java" \
    "$SRC/PeopleCounter.java" "$SRC/PeopleFrame.java" "$SRC/DisplayRotation.java" \
    tests/DetectorAcceptance.java tests/MailMessageAcceptance.java tests/ImageAcceptance.java \
    tests/DashboardAcceptance.java tests/SetupGuideAcceptance.java tests/LampLocatorAcceptance.java \
    tests/NotificationConditionAcceptance.java tests/RecipientDirectoryAcceptance.java \
    tests/PeopleCounterAcceptance.java tests/DisplayRotationAcceptance.java
for test in DetectorAcceptance ImageAcceptance MailMessageAcceptance DashboardAcceptance SetupGuideAcceptance LampLocatorAcceptance NotificationConditionAcceptance RecipientDirectoryAcceptance PeopleCounterAcceptance DisplayRotationAcceptance; do
    case "$test" in DetectorAcceptance|ImageAcceptance) class="$test";; *) class="jp.skydive.signaltower.$test";; esac
    "$JAVA" -cp "$OUT" "$class"
done
