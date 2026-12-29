package airhacks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import airhacks.zb.configuration.control.Configuration;
import airhacks.zb.discovery.control.SourceLocator;

public class AppArgumentsTest {

    public static void main(String... args) throws Exception {
        argumentsWithDefaultValues();
        argumentsWithCustomValues();
        argumentsWithPartialCustomValues();
        defaultArgumentsCreateTempDirectory();
        explicitlyConfiguredClassesDirectoryIsUsedAsIs();
        tempDirMarkerInCommandLineCreatesTempDirectory();
        parseClasspathWithMultipleEntries();
        parseClasspathWithSingleEntry();
        parseClasspathWithNoneSentinel();
        parseClasspathWithBlankValue();
        parseClasspathTrimsEntries();
        argumentsWithoutClasspathConfiguration();
        jarDirOptionOverridesOnlyJarDirectory();
        jarDirOptionCombinesWithPositionalArguments();
        jarDirOptionWinsOverPositionalJarDirectory();
        jarDirOptionWithoutValueIsRejected();
        unknownOptionIsRejected();
        System.out.println("AppArgumentsTest passed");
    }

    static void argumentsWithDefaultValues() throws Exception {
        var arguments = AppArguments.from();

        eq(SourceLocator.detectSourceDirectory().orElseThrow(), arguments.sourcesDirectory());
        // When using default <temp.dir>, a temporary directory is created
        truthy(!arguments.classesDirectory().toString().equals(AppArguments.TEMP_DIR_MARKER),
                "classesDirectory should not be the temp dir marker");
        eq(configuredJarDirectory(), arguments.jarDirectory());
        eq(configuredJarFileName(), arguments.jarFileName());

        Files.deleteIfExists(arguments.classesDirectory());
    }

    static void argumentsWithCustomValues() {
        var arguments = AppArguments.from(
                "custom/src",
                "custom/classes",
                "custom/jar",
                "custom.jar");

        eq(Path.of("custom/src"), arguments.sourcesDirectory());
        eq(Path.of("custom/classes"), arguments.classesDirectory());
        eq(Path.of("custom/jar"), arguments.jarDirectory());
        eq("custom.jar", arguments.jarFileName());
    }

    static void argumentsWithPartialCustomValues() throws Exception {
        var arguments = AppArguments.from("custom/src");

        eq(Path.of("custom/src"), arguments.sourcesDirectory());
        eq(configuredJarDirectory(), arguments.jarDirectory());
        eq(configuredJarFileName(), arguments.jarFileName());

        Files.deleteIfExists(arguments.classesDirectory());
    }

    static void defaultArgumentsCreateTempDirectory() throws Exception {
        var arguments = AppArguments.from();

        truthy(arguments.classesDirectory() != null, "classesDirectory should not be null");
        truthy(Files.exists(arguments.classesDirectory()), "classesDirectory should exist");
        truthy(Files.isDirectory(arguments.classesDirectory()), "classesDirectory should be a directory");
        truthy(arguments.classesDirectory().toString().contains("zb-classes-"),
                "classesDirectory name should contain zb-classes-");

        Files.deleteIfExists(arguments.classesDirectory());
    }

    static void explicitlyConfiguredClassesDirectoryIsUsedAsIs() {
        var explicitClassesDir = "classes-dir";
        var arguments = AppArguments.from("src/main/java", explicitClassesDir);

        eq(Path.of(explicitClassesDir), arguments.classesDirectory());
        eq(explicitClassesDir, arguments.classesDirectory().toString());
    }

    static void tempDirMarkerInCommandLineCreatesTempDirectory() throws Exception {
        var arguments = AppArguments.from("src/main/java", AppArguments.TEMP_DIR_MARKER);

        truthy(arguments.classesDirectory() != null, "classesDirectory should not be null");
        truthy(Files.exists(arguments.classesDirectory()), "classesDirectory should exist");
        truthy(Files.isDirectory(arguments.classesDirectory()), "classesDirectory should be a directory");
        truthy(arguments.classesDirectory().toString().contains("zb-classes-"),
                "classesDirectory name should contain zb-classes-");

        Files.deleteIfExists(arguments.classesDirectory());
    }

    static void parseClasspathWithMultipleEntries() {
        var classpath = AppArguments.parseClasspath("lib/a.jar:lib/b.jar");
        eq(List.of(Path.of("lib/a.jar"), Path.of("lib/b.jar")), classpath);
    }

    static void parseClasspathWithSingleEntry() {
        var classpath = AppArguments.parseClasspath("lib/a.jar");
        eq(List.of(Path.of("lib/a.jar")), classpath);
    }

    static void parseClasspathWithNoneSentinel() {
        eq(List.of(), AppArguments.parseClasspath(Configuration.NONE));
    }

    static void parseClasspathWithBlankValue() {
        eq(List.of(), AppArguments.parseClasspath(""));
        eq(List.of(), AppArguments.parseClasspath("   "));
        eq(List.of(), AppArguments.parseClasspath(null));
    }

    static void parseClasspathTrimsEntries() {
        var classpath = AppArguments.parseClasspath(" lib/a.jar : lib/b.jar ");
        eq(List.of(Path.of("lib/a.jar"), Path.of("lib/b.jar")), classpath);
    }

    static void argumentsWithoutClasspathConfiguration() {
        var arguments = AppArguments.from("custom/src", "custom/classes");
        eq(List.of(), arguments.classpath());
    }

    static void jarDirOptionOverridesOnlyJarDirectory() throws Exception {
        var arguments = AppArguments.from("--jar-dir", "custom/jar");

        eq(Path.of("custom/jar"), arguments.jarDirectory());
        eq(SourceLocator.detectSourceDirectory().orElseThrow(), arguments.sourcesDirectory());
        eq(configuredJarFileName(), arguments.jarFileName());

        if (arguments.isClassesDirTemporary())
            Files.deleteIfExists(arguments.classesDirectory());
    }

    static void jarDirOptionCombinesWithPositionalArguments() {
        for (var args : List.of(
                new String[] { "--jar-dir", "custom/jar", "custom/src", "custom/classes" },
                new String[] { "custom/src", "--jar-dir", "custom/jar", "custom/classes" },
                new String[] { "custom/src", "custom/classes", "--jar-dir", "custom/jar" })) {
            var arguments = AppArguments.from(args);
            eq(Path.of("custom/src"), arguments.sourcesDirectory());
            eq(Path.of("custom/classes"), arguments.classesDirectory());
            eq(Path.of("custom/jar"), arguments.jarDirectory());
        }
    }

    static void jarDirOptionWinsOverPositionalJarDirectory() {
        var arguments = AppArguments.from("custom/src", "custom/classes", "positional/jar", "custom.jar",
                "--jar-dir", "option/jar");

        eq(Path.of("option/jar"), arguments.jarDirectory());
        eq("custom.jar", arguments.jarFileName());
    }

    static void jarDirOptionWithoutValueIsRejected() {
        rejected("Missing directory after --jar-dir", "--jar-dir");
        rejected("Missing directory after --jar-dir", "--jar-dir", "");
        rejected("Missing directory after --jar-dir", "--jar-dir", "--other");
    }

    static void unknownOptionIsRejected() {
        rejected("Unknown option: --jar-dri", "--jar-dri", "custom/jar");
        rejected("Unknown option: --jar-dir=custom/jar", "--jar-dir=custom/jar");
    }

    static void rejected(String expectedMessage, String... args) {
        try {
            AppArguments.from(args);
        } catch (IllegalArgumentException e) {
            eq(expectedMessage, e.getMessage());
            return;
        }
        throw new AssertionError("expected rejection of " + List.of(args));
    }

    /// A no-CLI-arg invocation yields the configured values (`.zb`), falling back
    /// to the hardcoded defaults — not the defaults themselves, which diverge once
    /// `.zb` overrides them.
    static Path configuredJarDirectory() {
        return Path.of(Configuration.JAR_DIR.get(AppArguments.Defaults.JAR_DIR.asString()));
    }

    static String configuredJarFileName() {
        return Configuration.JAR_FILE_NAME.get(AppArguments.Defaults.JAR_FILE_NAME);
    }

    static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("expected [%s] but got [%s]".formatted(expected, actual));
    }

    static void truthy(boolean condition, String message) {
        if (!condition)
            throw new AssertionError(message);
    }
}
