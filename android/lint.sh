set -eu
source env.sh
B=$(ls -dt build/apk.* | head -1)
mkdir -p "$B/project/src/home/zhuzhik/community" "$B/project/bin" "$B/project/libs" "$B/user"
cp -R res AndroidManifest.xml "$B/project/"
cp src/*.java "$B/project/src/home/zhuzhik/community"
cp -R "$B/classes" "$B/project/bin/"
cp "$GSON" "$B/project/libs/"
export JAVA_TOOL_OPTIONS="-Duser.home=$PWD/$B/user"
cd "$B/project"
"$ANDROID_HOME/cmdline-tools/latest/bin/lint" --quiet --offline --text ../lint.txt .
head -60 ../lint.txt
