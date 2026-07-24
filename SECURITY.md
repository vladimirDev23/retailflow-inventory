# Security Policy

## Supported version

The `main` branch is the only supported version while the project is pre-1.0.

## Reporting a vulnerability

Do not open a public issue containing credentials, exploit details, or sensitive data.
Use GitHub private vulnerability reporting when it is available. Otherwise contact the
repository owner through the GitHub profile with a non-sensitive summary and request a
private channel.

Include:

- affected commit or version;
- impact and prerequisites;
- minimal reproduction steps;
- suggested mitigation, if known.

## Security boundaries

- The Compose environment is for local development and demonstration.
- Local passwords and the HS256 key must be supplied through environment variables.
- `.env`, private keys, keystores, IDE files, logs, and build outputs are excluded from
  version control.
- The repository does not contain production credentials.
- GitHub Actions scan Git history with Gitleaks and dependencies with OWASP
  Dependency-Check.

If a secret is accidentally committed, removing the file is not enough. Revoke or rotate
the credential first, then clean history through an explicitly reviewed procedure.
