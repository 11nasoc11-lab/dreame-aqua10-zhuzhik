set -eu
source env.sh
mkdir -p build/test
javac -encoding UTF-8 -cp "$GSON" -d build/test src/{Voice,Robot,Rotation,Dreame,Share,Routes,Alerts}.java test/*.java
java -cp "build/test:$GSON" home.zhuzhik.community.Check
java -cp "build/test:$GSON" home.zhuzhik.community.Transport
python3 test/verify.py
java -cp "build/test:$GSON" home.zhuzhik.community.Flow
