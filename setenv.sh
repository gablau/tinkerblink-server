# Puts a JDK 21 and a Maven 3.9 unpacked in buildtools/ (not in git) in front of the PATH:
#   source setenv.sh
# Without them in buildtools/ the PATH stays as it is (the java and mvn installed in the system).
_root="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" && pwd)"
_jdk="$(ls -d "$_root"/buildtools/jdk-21* 2>/dev/null | sort | tail -1)"
_mvn="$(ls -d "$_root"/buildtools/apache-maven-3.9* 2>/dev/null | sort | tail -1)"
if [ -n "$_jdk" ]; then
    export JAVA_HOME="$_jdk"
    export PATH="$_jdk/bin:$PATH"
else
    echo "no buildtools/jdk-21*: using the java in the PATH"
fi
if [ -n "$_mvn" ]; then
    export PATH="$_mvn/bin:$PATH"
else
    echo "no buildtools/apache-maven-3.9*: using the mvn in the PATH"
fi
unset _root _jdk _mvn
java --version
mvn -v
