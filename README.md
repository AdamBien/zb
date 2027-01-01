# zb (Zero Dependencies Builder)

**The entire build tool is a single ~30 KB `zb.jar`.** No install, no daemon, no plugin tree, no `~/.m2` — one tiny jar and a Java 25 runtime is the whole story.

Built with pure Java 25, zb compiles and packages your project with zero external dependencies — its own and, by default, yours. Projects that do need external JARs list them explicitly via the `classpath` property; zb never resolves or downloads anything.

<img src="dukebuilder.png" alt="Duke Builder" width="200">


## Why zb

- 🪶 **~30 KB, one jar** — the whole build tool fits in a single `zb.jar` you can read, commit, and copy anywhere
- 🚀 **Zero dependencies** — nothing to download but the jar itself; pure Java 25, no third-party libraries
- ⚡ **Instant builds** — no dependency resolution, no daemon warm-up; just `javac` and packaging
- 🔍 **Automatic main class detection** — no manifest boilerplate
- 📦 **Executable JAR generation** out of the box
- 🎯 **One command, zero config** — sensible defaults, optional `.zb` file when you want control

## Speed

No dependency resolution, no daemon, no warm-up — just `javac` and packaging. Cold-start, measured on LightMetal:

| Project | Build | Tests ([zunit](https://github.com/AdamBien/zunit)) |
|---------|-------|-------|
| [zb](https://github.com/AdamBien/zb) (builds itself) | **306 ms** | 6 unit tests in **547 ms** |
| [zsmith](https://github.com/AdamBien/zsmith) | **679 ms** | 18 unit tests in **1.3 s** |
| [lightmetal](https://github.com/AdamBien/lightmetal) | **662 ms** | 5 unit tests in **2.6 s** |

Build = compile + package the executable JAR.

Fast builds benefit AI coding agents as much as humans. A sub-second compile-package-test loop returns feedback almost instantly, so an agent can run more iterations with less waiting.

## Prerequisites

- Java 25 or later
- Git (for cloning the repository)

## Installation

### Quick Install (from latest release)

[`zbinstall`](zbinstall) is a single-file Java 25 script that fetches `zb.jar` and `zb.sh` from the latest GitHub release into the current directory:

```bash
# Fetch the installer and run it
curl -fsSLO https://raw.githubusercontent.com/AdamBien/zb/main/zbinstall
chmod +x zbinstall
./zbinstall

# Move both files onto your PATH
mv zb.jar zb.sh ~/bin/
```

The download is atomic — a partial download cannot replace an existing `zb.jar` or `zb.sh`.

Based on the [`java-cli-script`](https://airails.dev) skill from [airails.dev](https://airails.dev) — single-file, zero-dependency, shebang-launched Java 25 utilities.

### Build from Source

```bash
# Clone the repository
git clone https://github.com/AdamBien/zb.git
cd zb

# Bootstrap zb itself with the installer, then build
./zbinstall
java -jar zb.jar

# The executable JAR will be in zbo/app.jar
# Copy it (as zb.jar) along with the shell wrapper to your desired location
cp zbo/app.jar ~/bin/zb.jar
cp src/main/sh/zb.sh ~/bin/
chmod +x ~/bin/zb.sh
```

### Shell Wrapper

The `zb.sh` script provides a convenient way to run zb without typing `java -jar`:

```bash
# Instead of: java -jar zb.jar
zb.sh
```

## Usage

### Basic Usage

```bash
# Compile and package with defaults
java -jar zb.jar

# Custom source directory
java -jar zb.jar src/main/java

# Custom source and output directories
java -jar zb.jar src/main/java target/classes target/jar

# Override only the JAR output directory, everything else is detected or read from .zb
java -jar zb.jar --jar-dir target/jar

# Full customization (source, classes, jar directory, jar filename)
java -jar zb.jar src/main/java target/classes target/jar myapp.jar
```

`--jar-dir <dir>` applies to a single build and can be combined with the positional arguments. It takes precedence over the positional JAR directory, which takes precedence over `jar.dir` in `.zb`.

### Default Configuration

| Parameter | Default Value |
|-----------|---------------|
| Source Directory | `src/main/java`, `src` or current directory |
| Classes Directory | `<temp.dir>` (temporary directory) |
| JAR Output Directory | `zbo` |
| JAR Filename | `app.jar` |

## Configuration File (.zb)

zb supports configuration through a `.zb` [properties file](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Properties.html#load(java.io.Reader)) in your project root. If not present, zb will automatically create one with default values on first run.

### Supported Properties

| Property | Description | Default Value |
|----------|-------------|---------------|
| `sources.dir` | Source directory path | `<discovered by zb>` |
| `resources.dir` | Resources directory path | `<discovered by zb>` |
| `classes.dir` | Compiled classes output directory | `<temp.dir>` |
| `jar.dir` | JAR output directory | `zbo/` |
| `jar.file.name` | Name of the generated JAR file | `app.jar` |
| `post.build.hook` | Script to execute after a successful build | `<none>` |
| `classpath` | Colon-separated JARs (project-relative) to compile and run against | `<none>` |

### Example Configuration

```properties
# .zb configuration file
sources.dir=src/main/java
resources.dir=src/main/resources
classes.dir=<temp.dir>  # or specify a custom directory like target/classes
jar.dir=target/
jar.file.name=myapp.jar
```

### Auto-Discovery

When `sources.dir` or `resources.dir` are set to `<discovered by zb>`, the tool will automatically:
- Search for source directories in common locations (`src/main/java`, `src`, or current directory)
- Locate resource directories relative to the source directory

### Temporary Directory for Classes

When `classes.dir` is set to `<temp.dir>`, zb will:
- Create a unique temporary directory for compiled classes
- Display the temporary directory path during build
- Automatically clean up the directory after JAR creation
- This is the default behavior to avoid cluttering your project

### Post-Build Hook

zb can execute any script after a successful build. Configure `post.build.hook` in your `.zb` file:

```properties
# Run zunit tests after every successful build
post.build.hook=zunit
```

The hook receives build context as environment variables: `ZB_JAR_PATH`, `ZB_SOURCE_DIR`, `ZB_JAR_DIR`, `ZB_JAR_FILE_NAME`. A non-zero exit code is logged as a warning but does not fail the build.

### External JARs (classpath)

Projects that need external JARs list them explicitly in the `classpath` property, colon-separated:

```properties
classpath=lib/postgresql.jar:lib/commons-csv.jar
```

The entries are passed to [`javac`](https://docs.oracle.com/en/java/javase/25/docs/specs/man/javac.html) via `--class-path` and recorded in the JAR manifest as [`Class-Path`](https://docs.oracle.com/en/java/javase/25/docs/specs/jar/jar.html#class-path-attribute) URLs relative to the JAR's directory, so `java -jar zbo/app.jar` resolves them at runtime. The JARs stay where they are — nothing is copied, resolved, or downloaded. A missing entry produces a warning, not a build failure.

Limitations: entries must be project-relative paths, and paths containing spaces are unsupported (space separates manifest `Class-Path` entries).

## How It Works

1. **Source Discovery**: Automatically finds all Java files in the source directory
2. **Main Class Detection**: Identifies the main class for the executable JAR
3. **Compilation**: Compiles all Java files to bytecode
4. **Packaging**: Creates an executable JAR with proper [manifest](https://docs.oracle.com/en/java/javase/25/docs/specs/jar/jar.html#jar-manifest). The content of `version.txt` becomes the [`Implementation-Version`](https://docs.oracle.com/en/java/javase/25/docs/specs/jar/jar.html#main-attributes), and the `LICENSE` from the project root is packaged as `META-INF/LICENSE`

A failed build, such as a compilation error or an ambiguous main class, exits with a non-zero code.

## Testing with zunit

[zunit](https://github.com/AdamBien/zunit) is a zero-dependency, single-file Java test runner that integrates with zb. It reads the `.zb` configuration file to resolve the JAR classpath automatically:

```bash
# Build with zb, then run tests with zunit
zb && zunit
```

A [/zunit skill](https://github.com/AdamBien/airails/tree/main/java/zunit) is available for AI-assisted generation and execution of zunit tests.

## Publishing to Maven Central

[zcentral](https://github.com/AdamBien/zcentral) publishes the JAR built by zb from GitHub Actions, without Maven. It adds what Central [requires](https://central.sonatype.org/publish/requirements/) beyond the JAR: POM, sources, Javadoc, checksums, and signatures. The metadata comes from additional properties in `.zb`, which zb ignores.

## AI-Assisted Development

zb includes a [SKILL.md](SKILL.md) for use with [airails.dev](https://airails.dev) AI-assisted development workflows.

## Related Tools

- [zunit](https://github.com/AdamBien/zunit) — zero-dependency, single-file test runner that reads the `.zb` configuration
- [zcentral](https://github.com/AdamBien/zcentral) — publishes zb projects to Maven Central from GitHub Actions

## Architecture

<!-- sbce:generated:start — projection of the specs; do not edit; `/sbce apply` regenerates from the system doc + per-BC package docs -->
> Compile and package a Java project — dependency-free by default, with an optional explicit classpath — into a runnable JAR with one zero-configuration command.

**Vision:** A build tool so small and fast it disappears — one readable jar, no install, no waiting.

System doc: [`airhacks.zb`](src/main/java/airhacks/zb/package-info.java)

### Capabilities

- **configuration** — provide build settings from the project's `.zb` configuration file, creating it with defaults on first contact · [`spec`](src/main/java/airhacks/zb/configuration/package-info.java)
- **discovery** — locate the build inputs: source and resources directories, Java sources, the main class, and service configuration files · [`spec`](src/main/java/airhacks/zb/discovery/package-info.java)
- **prereqs** — ensure the directories a build needs exist before compilation and packaging · [`spec`](src/main/java/airhacks/zb/prereqs/package-info.java)
- **compiler** — compile a set of Java source files into a classes directory · [`spec`](src/main/java/airhacks/zb/compiler/package-info.java)
- **packer** — assemble compiled classes, resources, license, and version metadata into a runnable JAR · [`spec`](src/main/java/airhacks/zb/packer/package-info.java)
- **cleanup** — remove transient compilation output after the JAR is packaged · [`spec`](src/main/java/airhacks/zb/cleanup/package-info.java)
- **hook** — run a user-configured post-build command after a successful build · [`spec`](src/main/java/airhacks/zb/hook/package-info.java)
- **hints** — turn missing or broken build inputs into actionable guidance for the user · [`spec`](src/main/java/airhacks/zb/hints/package-info.java)
- **stopwatch** — measure and report the elapsed build time · [`spec`](src/main/java/airhacks/zb/stopwatch/package-info.java)
- **log** — print color-coded, severity-tagged messages to the console · [`spec`](src/main/java/airhacks/zb/log/package-info.java)

### Components

```mermaid
flowchart TD
  shell["application shell (airhacks)"]
  subgraph bcs["business components (airhacks.zb)"]
    configuration
    discovery
    prereqs
    compiler
    packer
    cleanup
    hook
    stopwatch
    hints
  end
  log
  shell --> configuration
  shell --> discovery
  shell --> prereqs
  shell --> compiler
  shell --> packer
  shell --> cleanup
  shell --> hook
  shell --> stopwatch
  discovery --> hints
  cleanup --> hints
  hook --> configuration
  hints --> log
  bcs -.->|"any BC may call"| log
```
<!-- sbce:generated:end -->

## Videos

[![zb - Zero Dependencies Builder](https://img.youtube.com/vi/7Bes0O3bPwo/0.jpg)](https://www.youtube.com/watch?v=7Bes0O3bPwo)
