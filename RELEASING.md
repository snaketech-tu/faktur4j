# Releasing

A release is made by pushing a tag. The [release workflow](.github/workflows/release.yml) does the rest:

1. It builds the tagged commit from scratch and runs everything CI runs: the tests, the KoSIT validator and the Docker smoke test.
2. It uploads the signed libraries to **Maven Central**.
3. It pushes the Docker image to the **GitHub Container Registry** (`ghcr.io/snaketech-tu/faktur4j`), for `linux/amd64` and `linux/arm64`.
4. It creates the **GitHub release** with the notes from [CHANGELOG.md](CHANGELOG.md) and the command line tool as zip and tar.

Nothing is published before step 1 has passed, and each step only starts when the one before it has succeeded.

## Versions

Versions follow [Semantic Versioning](https://semver.org/). The version of a release is the name of its tag without the `v`: the tag `v1.2.3` releases `1.2.3`. `version` in [gradle.properties](gradle.properties) is the version in development and always ends in `-SNAPSHOT`; a release does not change it.

A version with a suffix (`1.1.0-rc.1`, also `-alpha.N` and `-beta.N`) is a pre-release: it is marked as such on GitHub, and the image tags `latest`, `1` and `1.1` do not move.

## Releasing a version

1. In `CHANGELOG.md`, give the section of the version its date, `## [1.2.3] - 2027-01-31`, start a new empty `## [Unreleased]` section above it and update the links at the end. In `README.md` and `docs/`, change the version in the examples. Merge that to `main`.
2. Wait until CI on `main` is green.
3. Tag the commit on `main` and push the tag:

   ```shell
   git switch main && git pull
   git tag -a v1.2.3 -m "faktur4j 1.2.3"
   git push origin v1.2.3
   ```

   Without a shell, the tag can be made on github.com: "Releases", "Draft a new release", type the tag `v1.2.3` and choose "Create new tag on publish", target `main`, publish. The workflow then fills that release with the notes and the files.

4. Watch the run of the `Release` workflow. When the job `Maven Central` is done, the libraries wait in the [Central Portal](https://central.sonatype.com/publishing/deployments): look at them and press **Publish**. They appear on Maven Central some minutes later.
5. Set `version` in `gradle.properties` to the next version in development, for example `1.2.4-SNAPSHOT`.

The workflow refuses a tag that is not on `main`, a version without a dated section in the changelog, and a release without the secrets below.

**A version on Maven Central is final.** It can never be changed or removed. That is why the upload waits for a press on "Publish" by default. To publish without that step, set the repository variable `CENTRAL_PUBLISHING_TYPE` to `AUTOMATIC`.

## If a release fails

- **Before the job `Maven Central`:** nothing is public. Fix the problem on `main`, delete the tag (`git push origin :v1.2.3`, `git tag -d v1.2.3`) and tag again.
- **In the job `Maven Central`:** Central has refused the upload, and the log says why. Nothing is public. Drop the deployment in the Central Portal if it is listed there, then fix and tag again as above.
- **After it:** do not press "Publish" yet. Start the failed jobs again ("Re-run failed jobs"); pushing the image a second time is harmless. If that does not help, drop the deployment in the Central Portal, delete the image version and the tag, and start over.
- **A fault in the release itself, found before "Publish":** drop the deployment in the Central Portal, delete the GitHub release, the image versions and the tag, fix the problem on `main` and tag the same version again. Nothing of the version was final yet.
- **After "Publish":** the version is taken for good. Fix the problem and release the next patch version.

## Rehearsals

The same workflow runs as a rehearsal for every pull request that changes the release pipeline, and when it is started by hand ("Run workflow"). A rehearsal builds, checks and packs everything, including both Docker images, but signs nothing and publishes nothing.

CI checks on every pull request that the libraries meet the requirements of Maven Central (`./gradlew centralBundle -Pversion=0.0.0-ci`): the expected modules and nothing else, complete POM metadata, sources and Javadoc jars, and matching checksums.

## One-time setup

The release workflow needs an account on Maven Central, a signing key and four repository secrets. None of this is in the repository.

### 1. The namespace on Maven Central

The libraries are published as `eu.snaketech.faktur4j:faktur4j-*`. Maven Central only accepts them from the owner of the namespace `eu.snaketech`, and the proof is the domain `snaketech.eu`.

1. Sign in at [central.sonatype.com](https://central.sonatype.com).
2. Under "Namespaces", add `eu.snaketech`.
3. Add the TXT record that the Portal shows to the DNS of `snaketech.eu` and press "Verify Namespace".

### 2. The user token

In the Central Portal, open "Account", then "Generate User Token". The token has two parts, a name and a password. They are shown once.

### 3. The signing key

Maven Central only takes files that are signed with a PGP key whose public part is on a key server.

```shell
# The name and address become public; use the address you publish under.
gpg --quick-generate-key "SnakeTech <9079973+snaketech-tu@users.noreply.github.com>" rsa4096 sign 5y
gpg --list-secret-keys --keyid-format long           # shows the fingerprint
gpg --keyserver keyserver.ubuntu.com --send-keys <fingerprint>
gpg --armor --export-secret-keys <fingerprint>       # the value of the secret SIGNING_KEY
```

Keep a copy of the key and its passphrase in a safe place: users verify every later release against it.

### 4. The secrets

Under "Settings", "Secrets and variables", "Actions" of the repository, add these repository secrets:

| Secret | Value |
|---|---|
| `CENTRAL_USERNAME` | The name part of the user token |
| `CENTRAL_PASSWORD` | The password part of the user token |
| `SIGNING_KEY` | The private key in ASCII armour, from `-----BEGIN PGP PRIVATE KEY BLOCK-----` to the end |
| `SIGNING_PASSWORD` | The passphrase of the key |

The Docker image needs no secret: the workflow pushes it with the token that GitHub gives every run.

### 5. After the first release

The package of the Docker image starts out private. To let everyone pull it, open the package `faktur4j` on GitHub, then "Package settings", and change its visibility to public. Maven Central is public from the start.
