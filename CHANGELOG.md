# Changelog

All notable changes to this project will be documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Initial project baseline: engineering rules, architecture, testing and
  localisation documents.
- Gradle scaffold for `:app`, `:core:model`, and `:core:data`.
- SQLite persistence through SQLDelight.
- First TDD vertical slice: create notebook → page → ink stroke → reload.
- Minimal editor using Jetpack Ink, with English and Greek UI.
- Automated quality gates: Detekt, ktlint/Spotless, Android lint, Kover,
  Konsist architecture tests, and GitHub Actions CI.
