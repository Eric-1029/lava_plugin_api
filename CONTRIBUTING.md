# Contributing to lava_plugin_api

Thanks for your interest in lava_plugin_api. This repository holds the
Binder contracts that separate Android apps use to talk to each other: the
base negotiation (`api`), the math capability between Lava Note and the math
plugin (`math`), and the sync capability between Lava Note and Lava Connect
(`sync`). This guide covers how to build the project, how to check a change,
how a contract may change, what belongs in the repository, and the
conventions a pull request is expected to follow.

## Getting started

You need:

1. JDK 17
2. Android SDK Platform 37 (`platforms;android-37`)
3. `local.properties` with `sdk.dir`, or `ANDROID_HOME` set

Build with the Gradle wrapper:

```sh
./gradlew assembleRelease
```

Lava Note and the math plugin include this repository as a sibling checkout
(`../lava_plugin_api`) in a composite build, so they use the unpublished
artifacts directly. A composite build has one Android
Gradle plugin version, so change the version here and in those apps together.

Start with [docs/PROTOCOL.md](docs/PROTOCOL.md) before changing anything:
it is the released contract. [docs/PROTOCOL_POC.md](docs/PROTOCOL_POC.md)
has the detailed math blob formats and their history.

## Before you open a pull request

Run the checks. They need no device:

```sh
./gradlew :api:testDebugUnitTest :math:testDebugUnitTest :sync:testDebugUnitTest \
  :api:assembleRelease :math:assembleRelease :sync:assembleRelease \
  :api:lintDebug :math:lintDebug :sync:lintDebug
```

- The unit tests run under Robolectric and marshal every call through a
  `Parcel`, as a real Binder call would.
- The `*ContractFreezeTest` classes fail when a released name, version,
  transaction number, method signature, parcelable layout, format number or
  status code changes.

## Changing a contract

The two sides of a contract are separate apps, built and updated at
different times against different artifact versions. A change has to work
with every older or newer app on the other side.

- **Append only.** A capability grows by appending methods (and parcelable
  fields) under a new capability minor. Existing transaction numbers,
  parameter lists, parcelable layouts, blob formats and status codes never
  change within a capability major. A change that cannot be appended is a
  new major.
- **Freeze tests change with the contract.** Adding to a contract means adding
  to its freeze test. Editing an existing line of a freeze test is a protocol
  break and needs a new major.
- **Document the contract in the same change.** `docs/PROTOCOL.md` and the
  AIDL comments state what each side must do. If you change behaviour, update
  both, and keep the two in step.
- **State both sides' duties.** For each call, say what happens when it
  succeeds, when it fails, when it throws and when the other process dies.
  Also say which thread it runs on, and which side keeps the other process
  alive while the work goes on.
- **Validate what crosses the boundary.** Values that come from the other app,
  or from a remote device through it, are untrusted input. When an identifier
  can end up in a file name or a path, the validation in this artifact must
  make it safe for that.
- **Dependencies.** Every capability artifact depends on `api` only. Lava
  Connect is GPL-3.0 and this repository is Apache-2.0, so do not copy code
  from Connect here.

## What belongs in the repository

The repository holds the contracts and the tests that pin them. Keep
everything else local.

- **Documentation**: `docs/` holds protocol documentation that stays true of
  the current code. Plans, task lists, investigation notes and review records
  stay out of the repository. Put the reasoning a reviewer needs in the pull
  request description.
- **Code**: no implementation of either side. No evaluator, transport, storage
  or UI: those belong to the apps that serve or call the contract.
- **Build output**: never commit anything under `build/`, AARs, logs or
  temporary files. `.gitignore` covers the common cases.
- **Code comments**: explain the code itself. Do not point comments at
  documents or sections that only exist outside the repository.

## Commits and pull requests

- Keep a pull request to one topic, and link the issue it addresses.
- Write commit messages that say what changed and why.
- Commit with an email address you are happy to publish. GitHub's
  `ID+username@users.noreply.github.com` address works well.

## License of contributions

lava_plugin_api is licensed under the [Apache License, Version 2.0](LICENSE).
By submitting a pull request, patch or other contribution, you agree that it
is licensed under the same license, as described in section 5 of the Apache
License. You keep the copyright on what you write.

Only submit work you wrote yourself or have the right to submit. If a change
includes code from another project, say so in the pull request and keep that
code's original copyright and license notices.

## File headers

Every source file (`.java`, `.aidl`, `.kts`) starts with an SPDX license
line:

```java
// SPDX-License-Identifier: Apache-2.0
```
