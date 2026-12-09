plugins {
    id("net.neoforged.moddev") version "2.0.150"
}

neoForge {
    version = "21.1.268"
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

sourceSets.main {
    java.srcDir("../minecraft-client/src/main/java")
    java.srcDir("../neoforge-client/src/main/java")
    java.srcDir("../neoforge-client/pre-26.4/src/main/java")
    java.srcDir("../minecraft-1.21.1/src/main/java")
}

apply(from = rootProject.file("gradle/moddev-client.gradle.kts"))

modrinth {
    versionNumber.set("${project.version}+1.21.1-neoforge")
    loaders.add("neoforge")
    gameVersions.add("1.21.1")
    uploadFile.set(tasks.jar)
}
