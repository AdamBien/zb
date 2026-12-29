package airhacks;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import airhacks.zb.configuration.control.Configuration;
import airhacks.zb.discovery.control.ResourceLocator;
import airhacks.zb.discovery.control.SourceLocator;
import airhacks.zb.log.control.Log;

public record AppArguments(Path sourcesDirectory, Optional<Path> resourcesDirectory, Path classesDirectory,
        Path jarDirectory, String jarFileName, boolean isClassesDirTemporary, List<Path> classpath) {
    
    public static final String TEMP_DIR_MARKER = "<temp.dir>";
    static final String JAR_DIR_OPTION = "--jar-dir";

    public enum Defaults {
        CLASSES_DIR(TEMP_DIR_MARKER),
        JAR_DIR("zbo/");

        public static final String JAR_FILE_NAME = "app.jar";

        private final String path;

        Defaults(String path) {
            this.path = path;
        }

        public String asString() {
            return path;
        }

        public Path asPath() {
            return Path.of(this.path);
        }

    }

    /// Options may appear anywhere between the positional arguments.
    record CommandLine(List<String> positionals, Optional<String> jarDirectory) {

        static CommandLine parse(String... args) {
            var positionals = new ArrayList<String>();
            var jarDirectory = Optional.<String>empty();
            for (int i = 0; i < args.length; i++) {
                var arg = args[i];
                if (JAR_DIR_OPTION.equals(arg)) {
                    i++;
                    if (i == args.length || args[i].isBlank() || args[i].startsWith("--")) {
                        throw new IllegalArgumentException("Missing directory after " + JAR_DIR_OPTION);
                    }
                    jarDirectory = Optional.of(args[i]);
                } else if (arg.startsWith("--")) {
                    throw new IllegalArgumentException("Unknown option: " + arg);
                } else {
                    positionals.add(arg);
                }
            }
            return new CommandLine(List.copyOf(positionals), jarDirectory);
        }

        Optional<String> positional(int index) {
            return index < positionals.size() ? Optional.of(positionals.get(index)) : Optional.empty();
        }
    }

    /// Precedence of the JAR directory: `--jar-dir`, third positional argument, `.zb`, default.
    public static AppArguments from(String... args) {
        var commandLine = CommandLine.parse(args);
        var classesDir = commandLine.positional(1).orElseGet(() -> Configuration.CLASSES_DIR.get(Defaults.CLASSES_DIR.asString()));
        var isTemporary = TEMP_DIR_MARKER.equals(classesDir);
        var classesPath = isTemporary ? createTempDirectory() : Path.of(classesDir);
        
        return new AppArguments(
                commandLine.positional(0).map(Path::of).orElseGet(() -> SourceLocator.detectSourceDirectory().orElseThrow()),
                ResourceLocator.detectResourcesDirectory(),
                classesPath,
                Path.of(commandLine.jarDirectory()
                        .or(() -> commandLine.positional(2))
                        .orElseGet(() -> Configuration.JAR_DIR.get(Defaults.JAR_DIR.asString()))),
                commandLine.positional(3).orElseGet(() -> Configuration.JAR_FILE_NAME.get(Defaults.JAR_FILE_NAME)),
                isTemporary,
                classpathFromConfiguration());
    }

    static List<Path> classpathFromConfiguration() {
        return parseClasspath(Configuration.CLASSPATH.get(Configuration.NONE));
    }

    public static List<Path> parseClasspath(String value) {
        if (value == null || value.isBlank() || Configuration.NONE.equals(value)) {
            return List.of();
        }
        return Stream.of(value.split(":"))
                .map(String::trim)
                .filter(entry -> !entry.isBlank())
                .map(Path::of)
                .toList();
    }

    static Path createTempDirectory() {
        try {
            var tempDir = java.nio.file.Files.createTempDirectory("zb-classes-");
            Log.user("📁 creating temporary directory: %s".formatted(tempDir));
            return tempDir;
        } catch (java.io.IOException e) {
            throw new RuntimeException("Failed to create temporary directory", e);
        }
    }

    public void userInfo() {
        if (resourcesDirectory.isPresent()) {
            Log.user("🔍 sources: %s, resources: %s, classes: %s, JAR dir: %s, JAR file: %s".formatted(sourcesDirectory,
                    resourcesDirectory.get(), classesDirectory, jarDirectory, jarFileName));
        } else {
            Log.user(
                    "🔍 sources: %s, classes: %s, JAR dir: %s, JAR file: %s".formatted(sourcesDirectory, classesDirectory, jarDirectory, jarFileName));
        }
        if (!classpath.isEmpty()) {
            Log.user("🔍 classpath: %s".formatted(classpath));
        }
    }

}