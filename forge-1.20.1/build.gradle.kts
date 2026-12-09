plugins {
    id("net.neoforged.moddev.legacyforge") version "2.0.150"
}

legacyForge {
    version = "1.20.1-47.4.5"
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

sourceSets.main {
    java.srcDir("../minecraft-client/src/main/java")
}

apply(from = rootProject.file("gradle/moddev-client.gradle.kts"))

modrinth {
    versionNumber.set("${project.version}+1.20.1-forge")
    loaders.add("forge")
    gameVersions.add("1.20.1")
    uploadFile.set(tasks.named("reobfJar"))
}
