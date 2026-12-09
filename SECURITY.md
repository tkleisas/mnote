# Security policy

## Supported versions

mnote is pre-release. Security fixes are applied to the main branch; there are no
maintained release branches yet.

## Reporting a vulnerability

Please do not open a public issue for a security problem. Contact the maintainers
privately (for example through the repository's private security advisory
feature) with:

- a description of the issue and impact
- steps to reproduce or a proof of concept
- affected versions
- any suggested fix

We will acknowledge receipt as soon as practical and coordinate disclosure.

## Design assumptions

- mnote is local-first. It does not require an account or cloud service.
- The presentation server is intended for a trusted local network. It uses a
  random session token and an explicit accept prompt, but it is not designed to be
  exposed directly to the public internet.
- The viewer is read-only and cannot modify notes.
- Image recognition runs locally. The optional recognition-model download
  contacts Hugging Face only after explicit user consent; formula images are
  never uploaded.
- Release signing keys are never stored in the repository.
- Users should keep their devices and Android security patches up to date.
