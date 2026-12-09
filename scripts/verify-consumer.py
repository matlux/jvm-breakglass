#!/usr/bin/env python3
"""Verify the packaged library, independent nREPL client and console launchers.

Run after the root release build. Uses an empty Maven repository and a pinned,
checksum-verified Leiningen distribution; never deploys or changes user profiles.
"""
import argparse
from contextlib import contextmanager
import hashlib
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import time
from urllib.request import urlopen
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "target/consumer-verification"
LEIN_VERSION = "2.13.1"
LEIN_SHA256 = "2e4c36cbaef717d0fa589a1f95e4c526a1cb6c35b48dc92e6dbb30d6f8595b5c"


def run(command, name, *, cwd=WORK, env=None, input=None, timeout=300):
    log = WORK / (name + ".log")
    with log.open("w") as output:
        result = subprocess.run(command, cwd=cwd, env=env, input=input, text=True,
                                stdout=output, stderr=subprocess.STDOUT, timeout=timeout)
    if result.returncode:
        raise AssertionError(f"{name} exited {result.returncode}\n{log.read_text()[-12000:]}")
    return log.read_text()


def wait_for(check, process, log, timeout=30):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise AssertionError(f"Child exited {process.returncode}: {log.read_text()}")
        result = check()
        if result:
            return result
        time.sleep(0.05)
    raise AssertionError(f"Child readiness timed out: {log.read_text()}")


@contextmanager
def child(command, name, env):
    log = WORK / (name + ".log")
    with log.open("w") as output:
        process = subprocess.Popen(command, cwd=WORK, env=env, stdout=output, stderr=subprocess.STDOUT)
        try:
            yield process, log
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()
                    raise AssertionError(f"{name} required a forced kill; shutdown hung")


def assert_port_closed(port):
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=1):
            raise AssertionError(f"Listener survived process shutdown on port {port}")
    except ConnectionRefusedError:
        pass


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mvn", default="mvn")
    parser.add_argument("--lein-jar", type=Path, help="Use an already downloaded pinned JAR (checksum still checked)")
    args = parser.parse_args()
    mvn = shutil.which(args.mvn)
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if os.environ.get("JAVA_HOME") else shutil.which("java")
    if not mvn or not java:
        raise RuntimeError("Maven and Java must be available")
    if WORK.exists():
        shutil.rmtree(WORK)
    WORK.mkdir(parents=True)
    version = ET.parse(ROOT / "bootloader/pom.xml").findtext("{http://maven.apache.org/POM/4.0.0}version")
    artifact = ROOT / f"bootloader/target/jvm-breakglass-{version}.jar"
    if not artifact.is_file():
        raise RuntimeError("Run mvn -B -Prelease clean verify first")
    repo = WORK / "repository"
    fixture = WORK / "consumer"
    shutil.copytree(ROOT / "tests/consumer", fixture)
    maven = [mvn, "-B", f"-Dmaven.repo.local={repo}"]
    print("Installing built library and original POM into an empty Maven repository", flush=True)
    run(maven + ["-f", str(ROOT / "bootloader/pom.xml"),
                 "org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file",
                 f"-Dfile={artifact}", f"-DpomFile={ROOT / 'bootloader/pom.xml'}"], "install")
    run(maven + [f"-Dbreakglass.version={version}", "compile", "dependency:build-classpath",
                 "-Dmdep.outputFile=target/runtime-classpath.txt"], "consumer-build", cwd=fixture)
    installed = repo / f"net/matlux/jvm-breakglass/{version}/jvm-breakglass-{version}.jar"
    classpath = str(fixture / "target/classes") + os.pathsep + (fixture / "target/runtime-classpath.txt").read_text().strip()
    if str(installed) not in classpath.split(os.pathsep):
        raise AssertionError("Consumer did not resolve the isolated library JAR")
    lein = args.lein_jar.resolve() if args.lein_jar else WORK / "leiningen.jar"
    if not args.lein_jar:
        url = f"https://github.com/technomancy/leiningen/releases/download/{LEIN_VERSION}/leiningen-{LEIN_VERSION}-standalone.jar"
        with urlopen(url, timeout=60) as source, lein.open("wb") as destination:
            shutil.copyfileobj(source, destination)
    if hashlib.sha256(lein.read_bytes()).hexdigest() != LEIN_SHA256:
        raise AssertionError("Leiningen checksum mismatch")
    env = dict(os.environ, LEIN_HOME=str(WORK / "lein-home"), LEIN_NO_USER_PROFILES="1")
    # Prevent caller-specific JVM/classpath settings from disguising missing dependencies.
    for key in ("CLASSPATH", "JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS", "LEIN_JVM_OPTS"):
        env.pop(key, None)
    env["PATH"] = str(Path(java).parent) + os.pathsep + env.get("PATH", "")
    client = [java, "-cp", str(lein), "clojure.main"]

    def cli_eval(port, code, name):
        # Same CLI entry point as `lein repl :connect`, without a shell wrapper or user profile.
        output = run(client + ["-m", "leiningen.core.main", "repl", ":connect", f"127.0.0.1:{port}"],
                     name, env=env, input=code + "\n:repl/quit\n", timeout=60)
        if ("REGRESSION-CHECK-PASSED" not in output or "REPL-y" not in output
                or "Error loading namespace" in output or "Syntax error" in output):
            raise AssertionError(f"{name} did not complete its assertions:\n{output}")

    ready, stopped = WORK / "port.txt", WORK / "stopped.txt"
    with child([java, "-cp", classpath, "Consumer", str(ready), str(stopped), str(installed)], "consumer-process", env) as (process, log):
        port = wait_for(lambda: int(ready.read_text()) if ready.exists() and ready.read_text() else None, process, log)
        print("Checking independent client output, errors, session isolation and reconnection", flush=True)
        output = run(client + [str(ROOT / "tests/client-regression.clj"), str(port)], "client-regression", env=env, timeout=90)
        print(output.strip(), flush=True)
        cli_eval(port, '(do (assert (= "from-installed-jar" (.getObj net.matlux.NreplServer/instance "consumer-value"))) (println "REGRESSION-CHECK-PASSED"))', "lein-connect")
        if process.poll() is not None:
            raise AssertionError("Client disconnect terminated the host JVM")
    if not stopped.exists() or stopped.read_text() != "stopped":
        raise AssertionError("Consumer shutdown hook did not finish")
    assert_port_closed(port)

    for module, script in [("server-no-spring", "startServer.sh"), ("server", "startSpringServer.sh")]:
        command = ["sh", str(ROOT / f"examples/{module}/{script}")]
        launch_env = dict(env)
        if module == "server-no-spring":
            command.append("0")
        else:
            launch_env["JAVA_TOOL_OPTIONS"] = "-Drepl.port=0"
        with child(command, module, launch_env) as (process, log):
            def listener_port():
                match = re.search(r"Repl started successfully on Port = (\d+)", log.read_text())
                return int(match.group(1)) if match else None
            port = wait_for(listener_port, process, log)
            cli_eval(port, '(do (assert (= "The Art Department" (.getName (.getObj net.matlux.NreplServer/instance "department")))) (println "REGRESSION-CHECK-PASSED"))', module + "-client")
        assert_port_closed(port)
        print(f"{module}: launcher, live object access and process shutdown passed", flush=True)
    print("External consumer and client regression checks passed", flush=True)


if __name__ == "__main__":
    main()
