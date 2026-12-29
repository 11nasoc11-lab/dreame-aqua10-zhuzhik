set -eu
source env.sh
mkdir -p build/test
javac -encoding UTF-8 -cp "$GSON" -d build/test src/{Voice,Robot,Rotation,Dreame,Share,Routes,Alerts,HomeDisplay,Eyes}.java test/*.java
java -ea -cp "build/test:$GSON" home.zhuzhik.community.DisplayTest
java -cp "build/test:$GSON" home.zhuzhik.community.Check
java -cp "build/test:$GSON" home.zhuzhik.community.Transport
python3 test/verify.py
java -cp "build/test:$GSON" home.zhuzhik.community.Flow
