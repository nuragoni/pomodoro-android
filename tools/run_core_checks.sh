#!/usr/bin/env bash
# Compiles the platform-independent core (engine, analytics, sound synthesis) with kotlinc and runs its checks on the JVM.
# Needs: java + kotlinc on PATH (e.g. `sdk install kotlin`).
set -e
cd "$(dirname "$0")/../app/src"
mkdir -p /tmp/pomo_main && cat > /tmp/pomo_main/Main.kt <<'KT'
import com.pomodorostudy.app.CoreChecks
fun main() { val f = CoreChecks.runAll(); println(if (f == 0) "ALL PASSED" else "$f FAILED"); if (f != 0) kotlin.system.exitProcess(1) }
KT
kotlinc main/java/com/pomodorostudy/app/core/*.kt test/java/com/pomodorostudy/app/CoreChecks.kt /tmp/pomo_main/Main.kt -include-runtime -d /tmp/pomo_core.jar
java -cp /tmp/pomo_core.jar MainKt
