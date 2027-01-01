package airhacks.zb.packer.control;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

public class PackerTest {

    public static void main(String... args) throws IOException {
        addManifest();
        pathToJavaPackage();
        readVersionFromResourcesWhenRootMissing();
        readVersionFromProjectRootPreferredOverResources();
        readVersionFromProjectRootWhenNoResources();
        readVersionWhenAbsent();
        manifestIncludesImplementationVersion();
        manifestOmitsImplementationVersionWhenAbsent();
        relativeToJarForSiblingDirectory();
        relativeToJarForNestedJarDirectory();
        manifestIncludesClassPath();
        manifestOmitsClassPathWhenEmpty();
        libraryCarriesVersionWithoutMainClass();
        libraryWithoutVersionHasNoManifest();
        licenseFromProjectRootIsPackaged();
        licenseFromResourcesIsPreferred();
        System.out.println("PackerTest passed");
    }

    static void addManifest() throws IOException {
        var mainClass = Path.of("src", "main", "java", "airhacks", "App.java");
        var jarFile = Files.createTempFile("zb-test", ".jar");
        try (var jos = new JarOutputStream(Files.newOutputStream(jarFile, StandardOpenOption.CREATE))) {
            Packer.addManifest(jos, Optional.of(mainClass), Optional.empty(), List.of());
        }
        Files.deleteIfExists(jarFile);
    }

    static void pathToJavaPackage() {
        var path = Path.of("airhacks", "App");
        var javaPackage = Packer.pathToJavaPackage(path);
        eq("airhacks.App", javaPackage);
    }

    static void readVersionFromResourcesWhenRootMissing() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        var resources = Files.createTempDirectory("zb-resources");
        Files.writeString(resources.resolve("version.txt"), "2026.04.26.01\n");
        var version = Packer.readVersion(projectRoot, Optional.of(resources));
        contains(version, "2026.04.26.01");
    }

    static void readVersionFromProjectRootPreferredOverResources() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        var resources = Files.createTempDirectory("zb-resources");
        Files.writeString(projectRoot.resolve("version.txt"), "2026.05.26.01\n");
        Files.writeString(resources.resolve("version.txt"), "2026.04.26.01\n");
        var version = Packer.readVersion(projectRoot, Optional.of(resources));
        contains(version, "2026.05.26.01");
    }

    static void readVersionFromProjectRootWhenNoResources() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        Files.writeString(projectRoot.resolve("version.txt"), "2026.05.26.01\n");
        var version = Packer.readVersion(projectRoot, Optional.empty());
        contains(version, "2026.05.26.01");
    }

    static void readVersionWhenAbsent() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        var resources = Files.createTempDirectory("zb-resources");
        var version = Packer.readVersion(projectRoot, Optional.of(resources));
        if (version.isPresent())
            throw new AssertionError("expected empty version but got " + version.get());
    }

    static void manifestIncludesImplementationVersion() {
        var manifest = Manifestor.manifest("airhacks.App", Optional.of("2026.04.26.01"));
        var attribute = manifest.getMainAttributes().getValue("Implementation-Version");
        eq("2026.04.26.01", attribute);
    }

    static void manifestOmitsImplementationVersionWhenAbsent() {
        var manifest = Manifestor.manifest("airhacks.App", Optional.empty());
        var attribute = manifest.getMainAttributes().getValue("Implementation-Version");
        if (attribute != null)
            throw new AssertionError("expected no Implementation-Version but got " + attribute);
    }

    static void relativeToJarForSiblingDirectory() {
        var entries = Manifestor.relativeToJar(Path.of("zbo"), List.of(Path.of("lib/a.jar")));
        eq(List.of("../lib/a.jar"), entries);
    }

    static void relativeToJarForNestedJarDirectory() {
        var entries = Manifestor.relativeToJar(Path.of("build/out"), List.of(Path.of("lib/a.jar")));
        eq(List.of("../../lib/a.jar"), entries);
    }

    static void manifestIncludesClassPath() {
        var manifest = Manifestor.manifest(Optional.of("airhacks.App"), Optional.empty(), List.of("../lib/a.jar", "../lib/b.jar"));
        var attribute = manifest.getMainAttributes().getValue("Class-Path");
        eq("../lib/a.jar ../lib/b.jar", attribute);
    }

    static void manifestOmitsClassPathWhenEmpty() {
        var manifest = Manifestor.manifest("airhacks.App", Optional.empty());
        var attribute = manifest.getMainAttributes().getValue("Class-Path");
        if (attribute != null)
            throw new AssertionError("expected no Class-Path but got " + attribute);
    }

    static void libraryCarriesVersionWithoutMainClass() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        Files.writeString(projectRoot.resolve("version.txt"), "2026.05.26.01\n");
        try (var jar = libraryJar(projectRoot, Optional.empty())) {
            var attributes = jar.getManifest().getMainAttributes();
            eq("2026.05.26.01", attributes.getValue("Implementation-Version"));
            eq(null, attributes.getValue("Main-Class"));
        }
    }

    static void libraryWithoutVersionHasNoManifest() throws IOException {
        try (var jar = libraryJar(Files.createTempDirectory("zb-root"), Optional.empty())) {
            eq(null, jar.getManifest());
        }
    }

    static void licenseFromProjectRootIsPackaged() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        Files.writeString(projectRoot.resolve("LICENSE"), "from root");
        try (var jar = libraryJar(projectRoot, Optional.empty())) {
            eq("from root", content(jar, "META-INF/LICENSE"));
        }
    }

    static void licenseFromResourcesIsPreferred() throws IOException {
        var projectRoot = Files.createTempDirectory("zb-root");
        var resources = Files.createTempDirectory("zb-resources");
        Files.writeString(projectRoot.resolve("LICENSE"), "from root");
        Files.createDirectory(resources.resolve("META-INF"));
        Files.writeString(resources.resolve("META-INF/LICENSE"), "from resources");
        try (var jar = libraryJar(projectRoot, Optional.of(resources))) {
            eq("from resources", content(jar, "META-INF/LICENSE"));
        }
    }

    static JarFile libraryJar(Path projectRoot, Optional<Path> resources) throws IOException {
        var classes = Files.createTempDirectory("zb-classes");
        Files.writeString(classes.resolve("Library.class"), "");
        Packer.createJAR(projectRoot, classes, resources, projectRoot, "library.jar", Optional.empty());
        return new JarFile(projectRoot.resolve("library.jar").toFile());
    }

    static String content(JarFile jar, String entry) throws IOException {
        try (var in = jar.getInputStream(jar.getEntry(entry))) {
            return new String(in.readAllBytes());
        }
    }

    static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("expected [%s] but got [%s]".formatted(expected, actual));
    }

    static void contains(Optional<String> version, String expected) {
        if (version.isEmpty())
            throw new AssertionError("expected version containing [%s] but was empty".formatted(expected));
        if (!version.get().contains(expected))
            throw new AssertionError("expected [%s] to contain [%s]".formatted(version.get(), expected));
    }
}
