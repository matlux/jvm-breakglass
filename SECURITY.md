# Security

jvm-breakglass gives a connected nREPL client the ability to execute code with
the hosting application's privileges. Treat that connection as administrative
access, including access to application data and credentials.

- Keep the listener on loopback. Remote access should use an authenticated SSH
  tunnel with restricted access. Localhost binding does not protect against
  other processes or users sharing that network namespace.
- Start the listener only when needed and stop it after investigation.
- Do not expose unauthenticated remote JMX. The bundled launchers do not enable
  a remote JMX connector; host applications control their JMX configuration.
- Avoid untrusted Java deserialization in the host application. Updating this
  library cannot make an unsafe host deserialization endpoint safe.
- Review the host's resolved dependencies. Maven version mediation and
  application-server libraries can override the versions tested here.

## Versions and dependency checks

The 0.2.0 development branch upgrades the vulnerable legacy dependencies and
requires Java 17+. Version 0.1.0 and earlier contain known vulnerable dependency
defaults and are not maintained security branches. The development changes do
not patch existing Clojars artifacts; users need the next published release or
a reviewed build from this source.

CI tests the full Maven reactor and checks its resolved dependencies against
OSV, including the examples and test/provided scopes. A weekly run catches
new advisories. Findings and scan failures fail the security check; there is
no blanket suppression list. A clean result means no matching advisory was
reported at scan time, not that every application is immune to exploitation.

See [verification commands](bootloader/README.md) to reproduce the checks.

## Reporting

Send vulnerability details privately to mathieu@matlux.net. Include the
affected version, hosting environment, prerequisites and a minimal reproducer
where possible. Please avoid publishing credentials or sensitive application
data in GitHub issues.
