# Releasing

Publication, tags, GitHub Releases, authentication, repository protection changes, and the setup below each require explicit authorization. This document does not grant it, and nothing has been published.

## Setup

These steps are done once, by the repository owner.

1. Verify the `org.dblock.frontrun` namespace in the [Central Portal](https://central.sonatype.com), unless `org.dblock` is already verified there, which covers it. A new namespace needs a DNS TXT record on `dblock.org`, which the owner adds.
2. Create a Central Portal user token, and a GPG key whose public half is on a key server.
3. Create a GitHub environment named `release`, limited to the `master` branch, with no required reviewers. Add the secrets `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD` for the token, and `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE` for the key.
4. Remove the `pull_request` rule from the `master` ruleset, because the workflow pushes the release commit, the tag, and the next development version directly to `master`. Keep the force-push and deletion rules with no bypass actors, and read the effective rules back. Removing the rule permits direct pushes by every writer, not only the workflow, and ordinary development still goes through pull requests.

Maven Central has no trusted publishing, so the token and the key are secrets of the environment.

## Dispatching a Release

Dispatch the `Release` workflow on `master`. It does the following, in order, and stops at the first failure.

1. `java scripts/Release.java prepare` turns `0.1.0-SNAPSHOT` into `0.1.0` in every `pom.xml`, dates the `## 0.1.0 (Next)` changelog section and removes its placeholder, and sets the version in the README snippets.
2. It stops if the tag `v0.1.0` exists or Maven Central already has `0.1.0`.
3. It runs `mvn verify` and `java scripts/CheckPackage.java`, which builds real Maven and Gradle projects against the artifacts, on the release version.
4. It commits `Release v0.1.0` and tags it.
5. `mvn -Prelease deploy` builds the artifacts from that commit, with sources, Javadoc, and GPG signatures, and publishes them to Maven Central. The build is reproducible through `project.build.outputTimestamp`, so these are the artifacts that step 3 validated.
6. It pushes the commit and the tag, and creates the GitHub Release from the changelog section.
7. `java scripts/Release.java next` moves to `0.1.1-SNAPSHOT` with a new `## 0.1.1 (Next)` section, and the workflow pushes it.
8. It verifies the tag, the GitHub Release, and that Maven Central serves each pom. Central can take a while to show a published release, so the last step waits up to 30 minutes and then reports that the registry is slow, not that the release failed.

A minor or major version change is made in a pull request before the release, by setting the `-SNAPSHOT` version and the `(Next)` heading to the version wanted.

## Recovery

Never republish a version or move a tag. If the workflow fails, read what exists first: `git ls-remote --tags origin`, `gh release list`, and the Maven Central pages of the four artifacts. Then do only the missing steps by hand. If publishing succeeded but the push failed, push the release commit and tag, create the GitHub Release, and run `java scripts/Release.java next`. If publishing failed, nothing was pushed, and the workflow can be dispatched again.

## Validation Without a Registry

`java scripts/Release.java check` runs `prepare` and `next` in a temporary copy of the repository and verifies the poms, the changelog, and the README. It runs in the Package workflow. `mvn -Prelease verify -Dgpg.skip` builds the sources and Javadoc jars without signing. Neither publishes anything.
