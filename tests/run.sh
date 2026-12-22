set -e
CP=out/classes:$JSON_JAR:$A
java com.sun.tools.javac.Main -cp "$CP" -d out/test tests/Logic.java tests/Resume.java
java -ea -cp "out/test:$CP" local.pin.Logic
java -ea -cp "out/test:$CP" local.pin.Resume
python tests/dom.py
python tests/sql.py
python tests/saved_dom.py
