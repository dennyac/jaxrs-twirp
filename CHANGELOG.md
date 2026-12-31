# Changelog

All notable changes to this project are documented in this file. The format is
based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.1.1] - 2026-12-31

### Changed

- Upgrade Dropwizard from 5.0.2 to 5.0.3, which clears known advisories in its
  dependencies.

### Fixed

- `dropwizard-twirp`: the managed client docs now disable request gzip, which
  Twirp's Go server rejects.

## [0.1.0] - 2026-11-29

First release, published to Maven Central under `com.dennyac.twirp`.

### Added

- `jaxrs-twirp-core`: Jakarta REST runtime with protobuf and JSON codecs, Twirp
  errors and exception mappers, client helpers, and request context and auth
  support.
- `jaxrs-twirp-protoc`: `protoc` plugin that generates a service interface,
  JAX-RS resource, and client for each Twirp service, with a self-contained
  `shaded` JAR for raw `protoc` use.
- `dropwizard-twirp`: Dropwizard 5 bundle and managed client builder.

[Unreleased]: https://github.com/dennyac/jaxrs-twirp/compare/v0.1.1...HEAD
[0.1.1]: https://github.com/dennyac/jaxrs-twirp/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/dennyac/jaxrs-twirp/tree/v0.1.0
