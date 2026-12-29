# Release guide

GitHub Actions builds Tessera on JDK 25. JReleaser signs the Maven artifacts, publishes them through the Central Portal, and creates the GitHub release. The workflow pushes the `v<version>` tag at the commit that produced the staged artifacts.

| Artifact                                       | Destination     |
| ---------------------------------------------- | --------------- |
| `dev.nthings:tessera`                          | Maven Central   |
| `dev.nthings:tessera-compiler`                 | Maven Central   |
| `dev.nthings:tessera-markdown`                 | Maven Central   |
| `tessera-cli-<version>.zip` with agent skill and completions | GitHub Releases |
| `tessera-browsers-<version>.zip` with optional Playwright tools | GitHub Releases |
| Checksums, signatures, tag and Conventional Commits changelog | GitHub Releases |

Each Maven artifact includes a binary JAR, sources, Javadoc, a flattened POM, and a CycloneDX SBOM. Only those three libraries enter Central staging. The CLI ZIP includes runnable examples, a versioned API index and JDK 25 launchers. The optional tools ZIP carries Playwright and its driver. Browser executables require an explicit install. The experimental Wasm backend is available from source via `-Pwasm`.

## Repository setup

Allow the workflow's `GITHUB_TOKEN` to push the release and next development commits to `main` and create release tags and releases. Confirm GitHub Actions can start jobs and choose the repository visibility before publishing. Maven Central artifacts, including the source JARs, are public.

Set these GitHub Actions repository secrets for both the dry run and the live release:

| Secret | Value |
| --- | --- |
| `JRELEASER_GPG_SECRET_KEY` | Armored private signing key |
| `JRELEASER_GPG_PASSPHRASE` | Signing key passphrase |
| `JRELEASER_MAVENCENTRAL_USERNAME` | Central Portal token username authorized for `dev.nthings` |
| `JRELEASER_MAVENCENTRAL_PASSWORD` | Central Portal token password |

Publish the public signing key to a keyserver. The workflow imports the armored private key into a temporary GnuPG home after the build. JReleaser uses GnuPG to create and verify detached signatures. For a local dry run, import a disposable key into an isolated `GNUPGHOME`, set `JRELEASER_GPG_PASSPHRASE` and keep `--dry-run` enabled.

## Cut 1.0.0

1. Confirm CI passes on `main` and review the consumer docs and public API for the release.
2. Open **Actions > Release > Run workflow** on `main`, enter `1.0.0` and `1.1.0-SNAPSHOT`, and leave **dryRun** enabled. From a checkout, the equivalent is:

   ```sh
   gh workflow run release.yml --ref main -f releaseVersion=1.0.0 -f nextVersion=1.1.0-SNAPSHOT -f dryRun=true
   gh run list --workflow release.yml --branch main
   gh run watch RUN_ID --exit-status
   ```

3. Inspect the `release-diagnostics` artifact. The workflow commits the version locally before packaging so the installed CLI points at the release source. It runs the JVM and browser checks, stages the libraries and verifies both downloads from a fresh directory. The dry run calls `jreleaser full-release --dry-run` without pushing a commit, tag or artifact. Check the two ZIP entries in `checksums_sha512.txt`.
4. Dispatch again with **dryRun** disabled. The workflow pushes the verified commit, publishes to Central, tags the exact release commit, creates the GitHub release, then commits the next snapshot version.

   ```sh
   gh workflow run release.yml --ref main -f releaseVersion=1.0.0 -f nextVersion=1.1.0-SNAPSHOT -f dryRun=false
   gh run list --workflow release.yml --branch main
   gh run watch RUN_ID --exit-status
   ```

Use the ID of your dispatch from `gh run list` in place of `RUN_ID`. The workflow defaults the next version to the next minor snapshot. Set it explicitly for release candidates, for example `1.0.0-rc.1` followed by `1.0.0-SNAPSHOT`.

For local staging, use JDK 25 and Playwright's browser dependencies:

```sh
./mvnw -B -ntp -Pcli -pl tessera-cli -am package -DskipTests
tessera-cli/target/tessera/bin/tessera browsers install --with-deps
./mvnw -Ppublication,cli clean deploy
find target/staging-deploy/dev/nthings -type f | sort
```

To prepare GitHub downloads locally, check out the exact release commit, set `RELEASE_VERSION` to its Maven version and run the following after staging.

```sh
cp tessera-cli/target/tessera.zip "target/tessera-cli-$RELEASE_VERSION.zip"
jar --create --no-manifest --no-compress --file "target/tessera-browsers-$RELEASE_VERSION.zip" \
  -C tessera-cli/target/tessera/browser .
```

## Verify and recover

- Confirm `v1.0.0` points to the release-version commit, the GitHub release has the expected notes, and `main` is at `1.1.0-SNAPSHOT`.
- Download both ZIPs, `checksums_sha512.txt` and its `.asc` signature. With the trusted release key in your keyring, run `gpg --verify checksums_sha512.txt.asc checksums_sha512.txt` and `sha512sum --check checksums_sha512.txt`. Follow the [CLI install guide](docs/cli.md#install). Check that `tessera --json version` reports the tagged revision.
- Resolve `dev.nthings:tessera-compiler:1.0.0` in a fresh Maven repository and confirm its transitive `dev.nthings:tessera:1.0.0` dependency resolves. Build the [consumer example](docs/getting-started.md) with the published artifacts.
- After the first release, make [Getting started](docs/getting-started.md) and the [README](README.md) depend on the published version instead of a source install.
- If a run fails, inspect the JReleaser diagnostics, the Central Portal deployment, and the GitHub tag and release before retrying. When no artifact has been published and no tag exists, correct the failure and dispatch again.
- If Central published successfully but GitHub release creation failed, ensure `v1.0.0` points to the exact release commit. Rebuild the two downloads there as described above and run `jreleaser release --exclude-deployer-name=sonatype` from that commit with the release credentials and `JRELEASER_PROJECT_VERSION=1.0.0`. If only the final snapshot push failed, update the current `main` to the next development version with `./mvnw -Pcli,wasm versions:set -DnewVersion=1.1.0-SNAPSHOT` and push the version commit.
- Central releases are immutable. Publish a new patch version to correct an artifact that reached Central.
