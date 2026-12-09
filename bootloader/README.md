# Core library: build and tests

This module produces `net.matlux/jvm-breakglass`. See the [project README](../README.md)
for installation and embedding.

## Requirements

Maven 3.9+ and JDK 17+. The library emits Java 17 bytecode. The development
version is 0.2.0-SNAPSHOT; it has not been deployed to Clojars.

## Verification

From the repository root, run the complete reactor:

```sh
mvn -B -Prelease clean verify
```

This runs the core tests, both console examples, Spring MVC dispatcher tests,
and real HTTP tests of both packaged WARs on Tomcat 11. CI runs Java 17, 21 and 25.
The default runtime is Clojure 1.12.8 and nREPL 1.8.0; the vulnerable Clojure 1.6
compatibility leg has been removed.

To run only the core:

```sh
mvn -B -f bootloader/pom.xml -Prelease clean verify
```

Surefire runs Java registry tests and the Clojure test bridge. Failsafe exercises
socket evaluation, cloned sessions, cooperative interruption, Spring bean
access, listener restart/concurrency and JMX lifecycle. Tests check loopback
binding and the example suite verifies operation without Spring on the classpath.

Reports are under each module's `target/surefire-reports/` and
`target/failsafe-reports/`. For unit tests only, replace `verify` with `test`.

## Dependency security checks

Generate an inventory from the complete build, including runtime, provided and
test dependencies, then query the public OSV vulnerability database:

```sh
mvn -B -Prelease clean verify org.cyclonedx:cyclonedx-maven-plugin:2.9.3:makeAggregateBom \
  -DincludeTestScope=true -DincludeProvidedScope=true \
  -Dcyclonedx.skipNotDeployed=false -DoutputFormat=json
python3 -m unittest discover -s scripts -p 'test_*.py'
python3 scripts/check-vulnerabilities.py target/bom.json
```

The scanner sends package coordinates and versions, not source code. Known
findings fail the check; a missing inventory or failed API request also fails.
`target/security-report.json` contains the results. This checks known advisories
for resolved project dependencies; it is not an exploitability assessment or
a scan of the JDK, Maven plugins, container image or hosting application.

## Build output

The `release` profile generates the library, source and Javadoc JARs in
`bootloader/target/`. `verify` does not publish them. CI retains test reports and
the dependency scan; it does not deploy to Clojars.

To install only the library locally:

```sh
mvn -B -f bootloader/pom.xml -Prelease clean install
```

To generate browsable Javadocs:

```sh
mvn -B -f bootloader/pom.xml javadoc:javadoc
```

Open `bootloader/target/reports/apidocs/index.html`. For publication, see
[Releasing](../docs/releasing.md). The root and example aggregator POMs are
build-only; the core POM remains independently publishable.
