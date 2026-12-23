package net.azisaba.interchatmod.common.util;

import net.azisaba.interchatmod.common.InterChatMod;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class LibraryLoader {
    public static final String MAVEN_CENTRAL_MIRROR = "https://maven-central.storage-download.googleapis.com/maven2/";
    public static final String MAVEN_CENTRAL = "https://repo.maven.apache.org/maven2/";
    public static final Collection<String> NATIVE_LIBRARY_EXTENSIONS = Arrays.asList(".so", ".dylib", ".dll");
    public static final String WEBRTC_LIBRARY_DIR_PROPERTY = "webrtc.java.library.dir";
    public static final String WEBRTC_JAVA_VERSION = "1.0.2";
    public static final String WEBRTC_LIBRARY_URL_PATH = "dev/onvoid/webrtc/webrtc-java/" + WEBRTC_JAVA_VERSION + "/webrtc-java-" + WEBRTC_JAVA_VERSION + "-" + detectWebRTCPlatform() + ".jar";
    public static final String WEBRTC_LIBRARY_NAME = "webrtc-java-" + detectWebRTCPlatform();
    private static Throwable webRTCUnavailableReason = null;
    private static boolean hasDownloadedWebRTC = false;

    private static boolean downloadSingle(@NotNull String uri, @NotNull Path dest) throws URISyntaxException, IOException {
        URL url = new URI(uri).normalize().toURL();
        try (InputStream in = url.openStream()) {
            if (in.available() == 0) {
                return false;
            }
            Files.copy(in, dest);
        }
        return true;
    }

    public static void download(@NotNull String path, @NotNull Path dest) {
        try {
            if (!downloadSingle(MAVEN_CENTRAL_MIRROR + path, dest)) {
                throw new RuntimeException("Empty response from " + MAVEN_CENTRAL_MIRROR + path);
            }
        } catch (Exception e) {
            try {
                if (!downloadSingle(MAVEN_CENTRAL + path, dest)) {
                    throw new RuntimeException("Empty response from " + MAVEN_CENTRAL + path);
                }
            } catch (Exception ex) {
                RuntimeException ex2 = new RuntimeException(ex);
                ex2.addSuppressed(e);
                throw ex2;
            }
        }
    }

    public static void downloadWebRTC(@NotNull InterChatMod mod) {
        if (hasDownloadedWebRTC) return;
        try {
            Path tempDir = Files.createTempDirectory("interchatmod-temp-");
            registerRecursiveDeleteOnExit(tempDir);
            Path downloadDest = tempDir.resolve(WEBRTC_LIBRARY_NAME + ".jar");
            Path libraryPath = tempDir.resolve(System.mapLibraryName(WEBRTC_LIBRARY_NAME));
            mod.getLogger().info("Downloading {} to {}", WEBRTC_LIBRARY_URL_PATH, downloadDest);
            download(WEBRTC_LIBRARY_URL_PATH, downloadDest);
            mod.getLogger().info("Successfully downloaded {}; scanning for native library", downloadDest);
            try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(downloadDest))) {
                boolean found = false;
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null && !found) {
                    for (String extension : NATIVE_LIBRARY_EXTENSIONS) {
                        if (entry.getName().endsWith(extension)) {
                            mod.getLogger().info("Found {}; copying to {}", entry.getName(), libraryPath);
                            Files.copy(zip, libraryPath);
                            found = true;
                        }
                    }
                }
            }
            mod.getLogger().info("Setting {}={} to load library later", WEBRTC_LIBRARY_DIR_PROPERTY, tempDir);
            System.setProperty(WEBRTC_LIBRARY_DIR_PROPERTY, tempDir.toFile().getPath());
            hasDownloadedWebRTC = true;
        } catch (Exception e) {
            webRTCUnavailableReason = e;
            throw new RuntimeException(e);
        }
    }

    public static boolean hasDownloadedWebRTC() {
        return hasDownloadedWebRTC;
    }

    public static @Nullable Throwable getWebRTCUnavailableReason() {
        if (hasDownloadedWebRTC) return null;
        return webRTCUnavailableReason;
    }

    public static @NotNull String detectWebRTCPlatform() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch");
        String system;
        if (os.startsWith("windows")) {
            system = "windows";
        } else if (os.startsWith("mac")) {
            system = "macos";
        } else {
            system = "linux";
        }
        String cpu;
        if (arch.equals("amd64") || arch.equals("x86_64") || arch.equals("x86-64")) {
            cpu = "x86_64";
        } else if (arch.equals("arm64") || arch.equals("aarch64")) {
            cpu = "aarch64";
        } else {
            cpu = arch;
        }
        return system + "-" + cpu;
    }

    public static void registerRecursiveDeleteOnExit(Path rootPath) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (!Files.exists(rootPath)) return;

            try (Stream<Path> walk = Files.walk(rootPath)) {
                // パスを逆順にソートして、深い階層のファイルから順に削除する
                walk.sorted(Comparator.reverseOrder())
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException e) {
                                e.printStackTrace();
                            }
                        });
            } catch (IOException e) {
                e.printStackTrace();
            }
        }));
    }
}
