package airhacks.zb.packer.control;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/**
 * https://docs.oracle.com/javase/8/docs/technotes/guides/jar/jar.html
 * JAR file creator
 */
public interface Packer {

    String VERSION_FILE = "version.txt";
    String LICENSE_FILE = "LICENSE";
    Path LICENSE_ENTRY = Path.of("META-INF", LICENSE_FILE);

    static void createJAR(Path projectRoot, Path rootClassesDirectory, Optional<Path> rootResourcesDirectory, Path rootJARDirectory, String jarFileName, Optional<Path> mainClass) throws IOException {
        createJAR(projectRoot, rootClassesDirectory, rootResourcesDirectory, rootJARDirectory, jarFileName, mainClass, List.of());
    }

    static void createJAR(Path projectRoot, Path rootClassesDirectory, Optional<Path> rootResourcesDirectory, Path rootJARDirectory, String jarFileName, Optional<Path> mainClass, List<Path> classpath) throws IOException {
        var jarFile = rootJARDirectory.resolve(jarFileName);
        Files.createDirectories(rootJARDirectory);
        Files.deleteIfExists(jarFile);

        var versionFile = locateVersionFile(projectRoot, rootResourcesDirectory);
        var version = versionFile.flatMap(Packer::readVersionContent);
        var classPathEntries = Manifestor.relativeToJar(rootJARDirectory, classpath);

        try (var fos = Files.newOutputStream(jarFile, StandardOpenOption.CREATE_NEW);
             var jos = new JarOutputStream(fos)) {

            if (mainClass.isPresent() || version.isPresent()) {
                addManifest(jos, mainClass, version, classPathEntries);
            }

            try (var paths = Files.walk(rootClassesDirectory)) {
                paths.filter(path -> path.toString().endsWith(".class"))
                     .forEach(path -> addEntry(rootClassesDirectory, jos, path));
            }
            if(rootResourcesDirectory.isPresent()) {
                var dir = rootResourcesDirectory.get();
                try (var paths = Files.walk(dir)) {
                    paths.filter(Files::isRegularFile)
                         .filter(path -> !path.equals(dir.resolve(VERSION_FILE)))
                         .forEach(path -> addEntry(dir, jos, path));
                }
            }
            versionFile.ifPresent(file -> addEntry(jos, Path.of(VERSION_FILE), file));
            locateLicenseFile(projectRoot, rootResourcesDirectory).ifPresent(file -> addEntry(jos, LICENSE_ENTRY, file));
        }
    }

    static Optional<Path> locateVersionFile(Path projectRoot, Optional<Path> resourcesDirectory) {
        var rootCandidate = projectRoot.resolve(VERSION_FILE);
        if (Files.isRegularFile(rootCandidate)) {
            return Optional.of(rootCandidate);
        }
        return resourcesDirectory
                .map(dir -> dir.resolve(VERSION_FILE))
                .filter(Files::isRegularFile);
    }

    static Optional<Path> locateLicenseFile(Path projectRoot, Optional<Path> resourcesDirectory) {
        var packagedAsResource = resourcesDirectory
                .map(dir -> dir.resolve(LICENSE_ENTRY))
                .filter(Files::isRegularFile)
                .isPresent();
        return Optional.of(projectRoot.resolve(LICENSE_FILE))
                .filter(Files::isRegularFile)
                .filter(_ -> !packagedAsResource);
    }

    static Optional<String> readVersion(Path projectRoot, Optional<Path> resourcesDirectory) {
        return locateVersionFile(projectRoot, resourcesDirectory).flatMap(Packer::readVersionContent);
    }

    static Optional<String> readVersionContent(Path versionFile) {
        try {
            return Optional.of(Files.readString(versionFile).trim());
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    static void addManifest(JarOutputStream jos, Optional<Path> mainClass, Optional<String> version, List<String> classPathEntries) {
        var fullyQualifiedClassName = mainClass
                .map(Packer::pathToJavaPackage)
                .map(javaPackage -> javaPackage.replace(".java", ""));
        var manifest = Manifestor.manifest(fullyQualifiedClassName, version, classPathEntries);
        try {
            var entry = new JarEntry("META-INF/MANIFEST.MF");
            jos.putNextEntry(entry);
            manifest.write(jos);
            jos.closeEntry();
        } catch (IOException e) {
            throw new RuntimeException("Failed to add manifest to JAR: ", e);
        }
    }

    static String pathToJavaPackage(Path path) {
        return path.toString().replace(File.separator, ".");
    }

    static void addEntry(JarOutputStream jos, Path relativePath, byte[] content) {
        try {
            // JAR/ZIP entry names must use '/' regardless of the host OS separator
            var slashedPath = relativePath.toString().replace(File.separatorChar, '/');
            var entry = new JarEntry(slashedPath);
            jos.putNextEntry(entry);
            jos.write(content);
            jos.closeEntry();
        } catch (IOException e) {
            throw new RuntimeException("Failed to add file to JAR: " + relativePath, e);
        }
    }

    static void addEntry(Path rootClassesDirectory, JarOutputStream jarOutputStream, Path path) {
        addEntry(jarOutputStream, rootClassesDirectory.relativize(path), path);
    }

    static void addEntry(JarOutputStream jos, Path relativePath, Path file) {
        try {
            addEntry(jos, relativePath, Files.readAllBytes(file));
        } catch (IOException e) {
            throw new RuntimeException("Failed to add file to JAR: " + file, e);
        }
    }
}
