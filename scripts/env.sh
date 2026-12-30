# Finds the JDK and Android SDK; sourced by the other scripts.
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
[ -n "${JAVA_HOME:-}" ] || { [ -x "$HOME/Android/jdk/bin/java" ] && export JAVA_HOME="$HOME/Android/jdk"; }
[ -n "${ANDROID_HOME:-}" ] || { [ -d "$HOME/Android/sdk" ] && export ANDROID_HOME="$HOME/Android/sdk"; }
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}${ANDROID_HOME:+$ANDROID_HOME/platform-tools:}$PATH"
cd "$ROOT"
