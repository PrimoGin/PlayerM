# biên dịch thật cả giao diện Compose bằng thư viện lấy từ bản build-30: fullc.sh <repo> <thư mục ra>
R=$1; O=$2; G=/opt/gradle-8.14.3/lib; mkdir -p $O
KC=$(ls $G/kotlin-compiler-embeddable-*.jar $G/kotlin-stdlib-2*.jar $G/kotlin-reflect-*.jar $G/kotlin-script-runtime-*.jar $G/kotlin-daemon-embeddable-*.jar $G/kotlinx-coroutines-core-jvm-*.jar $G/annotations-*.jar $G/trove4j-*.jar 2>/dev/null | tr '\n' ':')
CP=$(ls /tmp/b30/PlayerM/app/*.jar | grep -v "/PlayerM-0" | tr '\n' ':')
rm -rf $O; mkdir -p $O
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS java -Xmx3g -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -Xplugin=/tmp/kotlinc/lib/compose-compiler.jar -jvm-target 17 -d $O -cp "$CP" $R/src/main/kotlin $R/src/main/java /home/claude/ext/sherpa204/sherpa-onnx/java-api/src/main/java 2>&1 | grep -v "^warning\|: warning:" | grep -A3 "error" | head -${3:-40}
[ -f $O/app/playerm/MainKt.class ] && echo "KOTLIN OK $(find $O -name '*.class' | wc -l) lớp"
