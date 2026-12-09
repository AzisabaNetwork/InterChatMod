plugins {
    id("net.neoforged.moddev") version "2.0.150"
}

neoForge {
    version = "26.4.0.0-beta"
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))

sourceSets.main {
    java.srcDir("../minecraft-client/src/main/java")
    java.srcDir("../neoforge-client/src/main/java")
    java.srcDir("../minecraft-26/src/main/java")
    java.srcDir("../minecraft-26/26.4/src/main/java")
    java.srcDir("../neoforge-26/src/main/java")
    resources.srcDir("../neoforge-26/src/main/resources")
}

apply(from = rootProject.file("gradle/moddev-client.gradle.kts"))

modrinth {
    versionNumber.set("${project.version}+26.4-neoforge")
    loaders.add("neoforge")
    gameVersions.add("26.4")
    uploadFile.set(tasks.jar)
}
