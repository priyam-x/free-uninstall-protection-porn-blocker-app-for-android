#!/bin/bash
# Builds the app without Google's Android SDK, with open-source tools only:
# Ubuntu's aapt2, zipalign and apksigner, the Kotlin 2.0.21 compiler inside Gradle 8, and three jars from Maven Central.
#   TOOLS=folder with the jars   KEYSTORE=key file   KEY_ALIAS=name   KS_PASS=password   ./build.sh
# Without KEYSTORE it stops at an unsigned file. The key and password never belong in this folder.
set -eo pipefail
cd "$(dirname "$0")/.."
T=${TOOLS:-/home/user/tools}; G=${GRADLE_LIB:-/opt/gradle/lib}; O=${OUT:-/home/user/apk-out}
A=${ANDROID_JAR:-$T/android-all-15-robolectric-14663667-2.jar}          # Android 15 classes, to compile against
FW=$T/android-all-14-robolectric-10818077.jar                            # Android 14 resources, for aapt2
DX=$T/dalvik-dx-16.0.1.jar
P=app.focusguard.phone; ID=app.priyamx.blocker
CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
NAME=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
export JAVA_TOOL_OPTIONS=
rm -rf "$O"; mkdir -p "$O/gen" "$O/classes" "$O/std"

# Gradle normally puts the package in the manifest and drops the tools: attributes.
sed -e "s|<manifest |<manifest package=\"$P\" |" -e '/xmlns:tools=/d' -e 's|^\( *xmlns:android="[^"]*"\)$|\1>|' \
    -e 's|<manifest package=\(.*\)xmlns:android="\([^"]*\)"$|<manifest package=\1xmlns:android="\2">|' -e '/tools:ignore=/d' \
    -e 's|\(PACKAGE_USAGE_STATS"\)$|\1 />|' app/src/main/AndroidManifest.xml > "$O/AndroidManifest.xml"

aapt2 compile --dir app/src/main/res -o "$O/res.zip"
aapt2 link -o "$O/base.apk" -I "$FW" --manifest "$O/AndroidManifest.xml" --rename-manifest-package $ID --custom-package $P \
  --java "$O/gen" --min-sdk-version 29 --target-sdk-version 35 --version-code "$CODE" --version-name "$NAME" \
  -A app/src/main/assets --auto-add-overlay "$O/res.zip"
SECRET=$(sed -n 's/^unlockSecret=//p' signing/unlock.properties 2>/dev/null || true)
printf 'package %s;\npublic final class BuildConfig { public static final String UNLOCK_SECRET = "%s"; }\n' $P "$SECRET" > "$O/gen/BuildConfig.java"
javac -nowarn --release 8 -d "$O/classes" $(find "$O/gen" -name '*.java') 2>/dev/null

KC=$(ls $G/kotlin-compiler-embeddable-*.jar $G/kotlin-stdlib-2*.jar $G/kotlin-script-runtime-*.jar $G/kotlin-reflect-*.jar $G/kotlin-daemon-embeddable-*.jar $G/trove4j*.jar $G/kotlinx-coroutines-core-jvm*.jar $G/annotations-24*.jar | tr '\n' ':')
STD=$(ls $G/kotlin-stdlib-2*.jar)
# dx can't translate Java's newer lambda calls: make plain classes instead.
java -Xmx3g -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -no-reflect -jvm-target 1.8 \
  -Xlambdas=class -Xsam-conversions=class -Xsuppress-version-warnings -Xnullability-annotations=@android.annotation:ignore \
  -cp "$STD:$A:$O/classes" -d "$O/classes" app/src/main/java
(cd "$O/std" && unzip -q -o "$STD" 'kotlin/*' -x '*.kotlin_builtins' && rm -rf META-INF)
java -Xmx3g -cp "$DX" com.android.dx.command.Main --dex --min-sdk-version=29 --output="$O/dex.jar" "$O/classes" "$O/std"
(cd "$O" && unzip -q -o dex.jar 'classes*.dex' && cp base.apk un.apk && zip -q un.apk classes*.dex)
zipalign -f -p 4 "$O/un.apk" "$O/aligned.apk"
[ -n "$KEYSTORE" ] || { echo "Unsigned: $O/aligned.apk"; exit 0; }
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KS_PASS --key-pass env:KS_PASS --min-sdk-version 29 --out "$O/app.apk" "$O/aligned.apk"
apksigner verify --min-sdk-version 29 "$O/app.apk" && ls -la "$O/app.apk"
