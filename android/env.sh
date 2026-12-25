export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-34.0.0}"
AJ="$ANDROID_HOME/platforms/android-35/android.jar"
CACHE="$HOME/.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/2.10.1"
GSON="${GSON:-$(find "$CACHE" -name 'gson-2.10.1.jar' 2>/dev/null | head -1)}"
test -f "$GSON" || { echo 'Set GSON to the absolute path of gson-2.10.1.jar'; exit 1; }
OUT="build/out"
