# Releasing

Release automation does not exist yet, and nothing has been published. This document is provisional.

Publication, tags, GitHub Releases, authentication, trusted-publisher setup, and repository protection changes each require explicit authorization. This document does not grant it.

## Planned Flow

The artifacts publish to Maven Central under the `org.dblock` group id. Proving ownership of that namespace needs a DNS TXT record on `dblock.org`, which the repository owner must add. A release will validate once, publish the exact validated artifacts, tag `v<version>`, and verify the registry state, the tag, and the GitHub Release. See the [Changelog](CHANGELOG.md) for the version that is next.
