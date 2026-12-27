#!/bin/bash
# Opens the app's screens on a computer with Robolectric. Run build.sh first (it uses its output).
#   RB=folder with lib/ (Robolectric 4.14.1 and what it needs, JUnit) and deps/ (android-all-15-robolectric-12650502.jar)
set -eo pipefail; export LC_ALL=C.UTF-8
cd "$(dirname "$0")"; R=$PWD
RB=${RB:-/home/user/rb}; G=${GRADLE_LIB:-/opt/gradle/lib}; O=${OUT:-/home/user/apk-out}; X=$O/screens; export JAVA_TOOL_OPTIONS=
AJ=$RB/deps/android-all-15-robolectric-12650502.jar; L=$(ls $RB/lib/*.jar | tr '\n' ':'); STD=$(ls $G/kotlin-stdlib-2*.jar)
KC=$(ls $G/kotlin-compiler-embeddable-*.jar $G/kotlin-stdlib-2*.jar $G/kotlin-script-runtime-*.jar $G/kotlin-reflect-*.jar $G/kotlin-daemon-embeddable-*.jar $G/trove4j*.jar $G/kotlinx-coroutines-core-jvm*.jar $G/annotations-24*.jar | tr '\n' ':')
rm -rf "$X"; mkdir -p "$X/cfg/com/android/tools" "$X/stubs" "$X/test"
printf 'android_resource_apk=%s\nandroid_merged_manifest=%s\nandroid_merged_assets=%s\nandroid_custom_package=app.focusguard.phone\n' "$O/base.apk" "$O/AndroidManifest.xml" "$R/../app/src/main/assets" > "$X/cfg/com/android/tools/test_config.properties"
javac -nowarn -d "$X/stubs" -cp "$AJ" $(find test-stubs -name '*.java') 2>&1 | (grep -v JAVA_TOOL || true)
java -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect -jvm-target 17 -Xnullability-annotations=@android.annotation:ignore -cp "$STD:$L$AJ:$O/classes" -d "$X/test" ScreenTest.kt
OPENS=$(for p in lang util io net security text; do echo --add-opens java.base/java.$p=ALL-UNNAMED; done)
java -Xmx3g -Drobolectric.offline=true -Drobolectric.usePreinstrumentedJars=false -Drobolectric.dependency.dir=$RB/deps $OPENS --add-opens java.desktop/java.awt.font=ALL-UNNAMED --add-opens java.base/jdk.internal.access=ALL-UNNAMED \
  -cp "$X/cfg:$X/test:$O/classes:$X/stubs:$L$STD:$AJ" org.junit.runner.JUnitCore app.focusguard.phone.ScreenTest
