# SCM Version Maven Extension
A maven 4 extension to manage the project version from SCM (GIT) in a simple way

[![Maven Central Version](https://img.shields.io/maven-central/v/dev.pretsa/scm-version-maven-extension?logo=apache%20maven&link=https%3A%2F%2Fsearch.maven.org%2F%23search%7Cga%7C1%7Cg%3Adev.pretsa%20AND%20a%3Ascm-version-maven-extension)](https://central.sonatype.com/artifact/dev.pretsa/scm-version-maven-extension)
[![GitHub Actions Workflow Status](https://img.shields.io/github/actions/workflow/status/pretsadev/scm-version-maven-extension/snapshot.yml?logo=Github)](https://github.com/pretsadev/scm-version-maven-extension/actions/workflows/snapshot.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=pretsadev_scm-version-maven-extension&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=pretsadev_scm-version-maven-extension)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=pretsadev_scm-version-maven-extension&metric=bugs)](https://sonarcloud.io/summary/new_code?id=pretsadev_scm-version-maven-extension)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=pretsadev_scm-version-maven-extension&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=pretsadev_scm-version-maven-extension)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=pretsadev_scm-version-maven-extension&metric=vulnerabilities)](https://sonarcloud.io/summary/new_code?id=pretsadev_scm-version-maven-extension)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=pretsadev_scm-version-maven-extension&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=pretsadev_scm-version-maven-extension)



# What is it for?
- Tracking the project version from SCM (GIT) instead of explicitly being written in POMs.
- `scm-version-maven-extension` does only one thing, compute the version and set it to `scm.version` property.
- `scm-version-maven-extension` is intended to be simple if it does not meet your requirements please check these awesome projects
  - [Maveniverse Nisse](https://github.com/maveniverse/nisse)
  - [jgitver-maven-plugin](https://github.com/jgitver/jgitver-maven-plugin)
  - [maven-git-versioning-extension](https://github.com/qoomon/maven-git-versioning-extension)
  - [ci-friendly-flatten-maven-plugin](https://github.com/outbrain-inc/ci-friendly-flatten-maven-plugin)

> [!IMPORTANT]  
> `scm-version-maven-extension` **only** resolves and sets the version during maven execution, it does not create new scm tags locally or remotely

> [!TIP]
> [JReleaser](https://jreleaser.org) is an excellent tool to create scm tags and manage releases

# Setup

> [!IMPORTANT]  
> This extension only works with Maven 4

```mermaid
sequenceDiagram
    autonumber
    actor User
    User->>.mvn/extensions.xml: Add `scm-version-maven-extension`
    User->>pom.xml: Set version as `scm.version` property
    User->>+Maven: Use maven as usual
    Maven-->>+scm-version-maven-extension: Loads extension
    scm-version-maven-extension-->>-Maven: Compute version from Git and populate `scm.version` property
    Maven->>-User: Version is present
```

1. `scm-version-maven-extension` is a core extension, to be used it must be registered by adding it into `.mvn/extensions.xml` file
```xml
<?xml version="1.0" encoding="UTF-8"?>
<extensions>
    <extension>
        <groupId>dev.pretsa</groupId>
        <artifactId>scm-version-maven-extension</artifactId>
        <version>VERSION</version>
    </extension>
</extensions>
```

2. Project version must be set to `scm.version` on POM
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.1.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.1.0 http://maven.apache.org/xsd/maven-4.1.0.xsd">
    <modelVersion>4.1.0</modelVersion>

    <groupId>com.example</groupId>
    <artifactId>my-app</artifactId>
    <version>${scm.version}</version>

</project>
```

3. Use maven as usual, `scm-version-maven-extension` will resolve `scm.version` property to the desired version on each run
```
[INFO] scm-version-maven-extension loaded
[INFO] scm.version property computed to [1.2.4-SNAPSHOT] as the [NEXT PATCH SNAPSHOT]
```

4. Debug level logging can be enabled to get more information by passing `-Dmaven.logger.log.dev.pretsa=debug` to maven
```
[INFO] scm-version-maven-extension loaded
[DEBUG] Working directory is /project/path
[DEBUG] No user defined property for version type, value set to NEXT
[DEBUG] No user defined property for next version component, value set to PATCH
[DEBUG] No user defined property for version qualifier, value set to SNAPSHOT
[DEBUG] No user defined property for tag mode, value set to NEAREST
[DEBUG] No user defined property for tag prefix, value set to any
[INFO] scm.version property computed to [1.2.4-SNAPSHOT] as the [NEXT PATCH SNAPSHOT]
```

# Configurations

To keep it simple `scm-version-maven-extension` assumes that
- The project version is in [Semantic Version](https://semver.org/) style (MAJOR.MINOR.PATCH) .e.g. `1.2.3`
- The project version has only two variants
  - RELEASE which has no suffix e.g. `1.2.3`
  - SNAPSHOT which has `-SNAPSHOT` suffix e.g. `1.2.3-SNAPSHOT`
- `scm-version-maven-extension` works with both annotated and lightweight Git tags

## Tag conventions
- A release tag is `[prefix[separator]]v MAJOR.MINOR.PATCH` e.g. `1.2.3`, `v1.2.3`, `myapp-1.2.3`, `myapp-v1.2.3`, the `v` is always optional
- Any other tag is not a release and is ignored e.g. `1.2.3-rc.1`, `1.2.3+build.5`, `1.2.3.4`, `1.2.3-SNAPSHOT`
- By default any prefix ending with a dash is accepted, which is loose e.g. `rc-1.2.3` counts as the release `1.2.3` and in a monorepo every component competes for the version. A prefix can be configured, see option 5
- Which release tag is the current one depends on the tag mode, see option 4
- Release tags on commits not reachable from `HEAD` e.g., on an unmerged branch, are ignored

## `scm-version-maven-extension` has five main options that can be combined to get the desired behavior

### 1. Version type: This tells `scm-version-maven-extension` what version to compute
> [!NOTE]  
> Defaults to `NEXT` if no option is supplied

| Version type | Activate with | Description           |
|--------------|---------------|-----------------------|
| CURRENT      | scm.current   | The *current* version |
| NEXT         | scm.next      | The *next* version    |


### 2. Next version component: When the version type is NEXT, this tell `scm-version-maven-extension` what version component to increment
> [!NOTE]  
> Defaults to `PATCH` if no option is supplied

| Version type | Activate with | Description                                 |
|--------------|---------------|---------------------------------------------|
| PATCH        | scm.patch     | The patch component e.g. `1.2.3` -> `1.2.4` |
| MINOR        | scm.minor     | The minor component e.g. `1.2.3` -> `1.3.0` |
| MAJOR        | scm.major     | The major component e.g. `1.2.3` -> `2.0.0` |


### 3. Version qualifier (variant): This tells `scm-version-maven-extension` what variant to compute
> [!NOTE]  
> Defaults to `SNAPSHOT` if no option is supplied

| Version type | Activate with | Description                                                              |
|--------------|---------------|--------------------------------------------------------------------------|
| RELEASE      | scm.release   | Will compute the version without any suffix e.g. `1.2.3`                 |
| SNAPSHOT     | scm.snapshot  | Will compute the version adding `-SNAPSHOT` suffix e.g. `1.2.3-SNAPSHOT` |


### 4. Tag mode: This tells `scm-version-maven-extension` which release tag is the current version
> [!NOTE]  
> Defaults to `NEAREST` if no option is supplied

| Tag mode | Activate with | Description |
|----------|---------------|-------------|
| NEAREST  | scm.nearest   | The nearest release tag walking back from `HEAD` following the first parent only, like `git describe --first-parent`. A release tag on a merged branch e.g., tagged on the branch tip before merging it back, is not on that path and is ignored |
| HIGHEST  | scm.highest   | The highest release tag reachable from `HEAD` through any parent, the version wins regardless of the order the tags were created in |

Having merged a release branch tagged `1.2.0` on its tip back into a `main` that is still on `1.1.0`
```mermaid
 gitGraph
     commit id: "A"
     commit id: "B" tag: "1.1.0"
     branch release
     checkout main
     commit id: "C"
     checkout release
     commit id: "R" tag: "1.2.0"
     checkout main
     merge release
```
- `NEAREST` computes the current version to `1.1.0`, `1.2.0` is only reachable through the second parent of the merge
```
mvn verify -Dscm.current -Dscm.release
```
- `HIGHEST` computes the current version to `1.2.0`
```
mvn verify -Dscm.current -Dscm.release -Dscm.highest
```


### 5. Tag prefix: This tells `scm-version-maven-extension` which tags are the releases of this project
> [!NOTE]  
> Defaults to any prefix if no option is supplied

| Option              | Activate with          | Description |
|---------------------|------------------------|-------------|
| Prefix              | scm.prefix             | Only the tags starting with the prefix are releases, its value is the prefix e.g. `-Dscm.prefix=app` matches `app-1.2.3` and `app-v1.2.3` and ignores `lib-9.0.0`, `rc-1.2.3` or `myapp-1.2.3` |
| Prefix separator    | scm.prefix.separator   | What separates the prefix from the version, its value is the separator. Defaults to `-`, only meaningful together with the prefix |

Unlike the other options these two use their value: `-Dscm.prefix=app` means the prefix `app`, an empty or absent value means no prefix.

- A monorepo tagging its components e.g., `app-1.2.3` and `lib-9.0.0`, only the `app` releases count
```
mvn verify -Dscm.prefix=app
```
- A prefix with a custom separator e.g., `app_1.2.3` and `app_v1.2.3`
```
mvn verify -Dscm.prefix=app -Dscm.prefix.separator=_
```
- Slashed tags e.g., `release/1.2.3`
```
mvn verify -Dscm.prefix=release -Dscm.prefix.separator=/
```
- A prefix glued to the version e.g., `JDK17.0.1`
```
mvn verify -Dscm.prefix=JDK -Dscm.prefix.separator=
```

## Shorthand options
> [!TIP]  
> Shorthand options are available for easier usage

| Shorthand option        | Equivalent options                  |
|-------------------------|-------------------------------------|
| scm.next.patch.release  | scm.next + scm.patch + scm.release  |
| scm.next.minor.release  | scm.next + scm.minor + scm.release  |
| scm.next.major.release  | scm.next + scm.major + scm.release  |
| scm.next.patch.snapshot | scm.next + scm.patch + scm.snapshot |
| scm.next.minor.snapshot | scm.next + scm.minor + scm.snapshot |
| scm.next.major.snapshot | scm.next + scm.major + scm.snapshot |

## Example
With that in mind, having a Git repository with the illustrated structure.
```mermaid
gitGraph
    commit id: "C1"
    commit id: "C2" tag: "1.2.3"
    commit id: "C3"
    commit id: "C4"
```

- Current release version will compute the version to `1.2.3`
```
mvn verify -Dscm.current -Dscm.release
```
- Current snapshot version will compute the version to `1.2.3-SNAPSHOT`
```
mvn verify -Dscm.current -Dscm.snapshot
```
- Next patch snapshot version will compute the version to `1.2.4-SNAPSHOT` 
```
mvn verify -Dscm.next -Dscm.patch -Dscm.snapshot
``` 
- Next patch snapshot version (shorthand) will compute the version to `1.2.4-SNAPSHOT`
```
mvn verify -Dscm.next.patch.snapshot
``` 
- Next patch release version will compute the version to `1.2.4`
```
mvn verify -Dscm.next -Dscm.patch -Dscm.release
``` 
- Next patch release version (shorthand) will compute the version to `1.2.4`
```
mvn verify -Dscm.next.patch.release
``` 
- Next minor release version will compute the version to `1.3.0`
```
mvn verify -Dscm.next -Dscm.minor -Dscm.release
``` 
- Next minor release version (shorthand) will compute the version to `1.3.0`
```
mvn verify -Dscm.next.minor.release
```

# When the version cannot be computed

> [!NOTE]
> Options are activated by their presence, values are ignored e.g., `-Dscm.next=false` activates `NEXT`. The only exceptions are `scm.prefix` and `scm.prefix.separator`, whose value is the prefix and its separator

Snapshot and release versions are handled the same way, there is no fail fast for one and fallback for the other
- When there is no version history at all a default version of `0.0.0` is assumed and a warning is logged
- When the version cannot be determined reliably the build fails instead of silently computing a wrong version

- Project path is not a valid git repository
```
[WARNING] Not a git repository [/project/path]
[WARNING] No current version found in /project/path, assuming default version [0.0.0]
```

- Project repository does not have any commits yet
```
[WARNING] Git repository [/project/path] does not have any commit yet
[WARNING] No current version found in /project/path, assuming default version [0.0.0]
```

- Project git repository does not contain any release tag reachable from `HEAD`, this is the normal state of a project before its first release
```
[WARNING] No current version found in /project/path, assuming default version [0.0.0]
```

- Project is a shallow clone, its history is incomplete so it cannot be determined which release tag is the current one, whatever the tag mode. This is the default checkout depth of many CI systems e.g., `actions/checkout` needs `fetch-depth: 0`
```
[ERROR] Shallow git repository [/project/path], fetch the full history to compute the version e.g., git fetch --unshallow
```

- Conflicting options e.g., `mvn verify -Dscm.current -Dscm.next` or `mvn verify -Dscm.nearest -Dscm.highest`, the build fails with the cause instead of continuing with an unresolved `${scm.version}`
```
[ERROR] Multiple version types present, only one is allowed [NEXT, CURRENT].
[ERROR] Multiple tag modes present, only one is allowed [NEAREST, HIGHEST].
```

- A prefix separator without a prefix e.g., `mvn verify -Dscm.prefix.separator=_`, it would be ignored silently otherwise
```
[ERROR] Tag prefix separator present, but no tag prefix is defined.
```

# Performance
Release tags are listed first, then the history is walked back from `HEAD` until the current release is found, so the cost grows with the distance to that release and not with the size of the repository.

- `NEAREST` follows the first parent only and stops at the first tagged commit, like `git describe --first-parent`
- `HIGHEST` has to prove that no higher release is reachable and stops as soon as the highest release tag is met

On a 100k commits repository both take well under 100ms, in the same ballpark as `git describe`.

Two situations cost more, both stay well below a second on a 100k commits repository
- In `HIGHEST` mode, release tags with a version higher than every reachable release e.g., tagged squash-merged branches, force the whole history to be walked
- Thousands of loose tag refs e.g., after `git tag` without a `git gc`, as every annotated loose tag has to be read. Packed refs e.g., from a clone or a `git gc`, carry the tag target with them
