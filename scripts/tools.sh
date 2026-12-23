# Sourced by the other scripts, from the root of the repository: sets JAVA_HOME to a Java 21 or later and MVN to a Maven that Tycho accepts
# (3.9.9 or later). What the machine lacks is downloaded once into .tools/, at the versions below, checked against their digests.
MAVEN_VERSION=3.9.16
MAVEN_SHA512=831a8591fe20c8243b1dbe7d71e3244f31d1665b0804b2e825e38cbbe5ce0cafb8338851f90780735568773e0a6cd07bbec107cda0b896b008b861075358b6f6
JDK_RELEASE=21.0.13.1_2
JDK_SHA256=bb8a93f9ae6e7a693b2b721e85dbeff26ae1a77447985a8d7afcdd9c7cf6222e
MAVEN_URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$MAVEN_VERSION/apache-maven-$MAVEN_VERSION-bin.tar.gz"
JDK_URL="https://github.com/adoptium/temurin21-binaries/releases/download/jdk-$(echo $JDK_RELEASE | sed 's/_/%2B/')/OpenJDK21U-jdk_x64_linux_hotspot_$JDK_RELEASE.tar.gz"

# fetch <url> <SHA-256|SHA-512> <digest> <folder>: unpacks a tar.gz, without its root folder; the folder appears only once complete
fetch() {
  [ -d "$4" ] && return 0
  echo "Downloading $1"
  rm -rf .tools/download
  mkdir -p .tools/download/content
  # With the Java at hand (17 or later): the Jenkins agent has no curl
  java=java
  if [ -n "${JAVA_HOME:-}" ]; then java="$JAVA_HOME/bin/java"; fi
  "$java" scripts/Download.java "$1" .tools/download/archive "$2" "$3"
  tar -xzf .tools/download/archive -C .tools/download/content --strip-components=1
  mv .tools/download/content "$4"
  rm -rf .tools/download
}

java_major() { "$1/bin/java" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p'; }

if [ -z "${JAVA_HOME:-}" ] || [ "$(java_major "$JAVA_HOME")" -lt 21 ] 2>/dev/null; then
  case "$(uname -s)-$(uname -m)" in
    Darwin-*) JAVA_HOME="$(/usr/libexec/java_home -v 21)" ;;
    Linux-x86_64)
      found=
      for home in /usr/lib/jvm/*21*; do
        # A JDK (javac), not a runtime alone
        if [ -x "$home/bin/javac" ] && [ "$(java_major "$home")" = 21 ]; then found="$home"; break; fi
      done
      if [ -z "$found" ]; then
        echo "No JDK 21 in /usr/lib/jvm, which holds: $(ls /usr/lib/jvm 2>/dev/null | tr '\n' ' ')"
        fetch "$JDK_URL" SHA-256 "$JDK_SHA256" ".tools/jdk-$JDK_RELEASE"
        found="$PWD/.tools/jdk-$JDK_RELEASE"
      fi
      JAVA_HOME="$found" ;;
    *) echo "Set JAVA_HOME to a Java 21 or later" >&2; return 1 ;;
  esac
fi
export JAVA_HOME
fetch "$MAVEN_URL" SHA-512 "$MAVEN_SHA512" ".tools/maven-$MAVEN_VERSION"
MVN="$PWD/.tools/maven-$MAVEN_VERSION/bin/mvn"
