import org.gradle.api.tasks.compile.JavaCompile

plugins {
    id("net.fabricmc.fabric-loom") version "1.19-SNAPSHOT"
}

val minecraftVersion = "26.4"
val loaderVersion = "0.20.1"
val fabricVersion = "0.169.2+26.4"
val archivesBaseName = "InterChatMod-${project.name}"
val adventureVersion = project.property("adventureVersion")
val webrtcVersion = project.property("webrtcVersion")
val bcVersion = project.property("bcVersion")

repositories {
    mavenCentral()
    maven {
        url = uri("https://api.modrinth.com/maven")
        content { includeModule("maven.modrinth", "yacl") }
    }
    maven { url = uri("https://maven.terraformersmc.com/releases/") }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricVersion")
    implementation("maven.modrinth:yacl:3.9.12+26.4-fabric")
    implementation("com.terraformersmc:modmenu:22.0.0-beta.2")

    implementation(project(":common"))
    include(project(":common"))
    include("net.kyori:adventure-api:$adventureVersion")
    include("net.kyori:adventure-key:$adventureVersion")
    include("net.kyori:examination-api:1.3.0")
    include("net.kyori:examination-string:1.3.0")
    include("net.kyori:adventure-text-serializer-legacy:$adventureVersion")
    include("net.kyori:adventure-text-serializer-json:$adventureVersion")
    include("net.kyori:adventure-text-serializer-gson:$adventureVersion")
    include("net.kyori:option:1.1.0")
    include("org.java-websocket:Java-WebSocket:1.5.4")
    include("de.marhali:json5-java:3.0.0")

    val includeResourcesInJar = configurations.create("includeResourcesInJar") {
        isCanBeResolved = true
        isCanBeConsumed = false
    }
    includeResourcesInJar(project(":common")) {
        isTransitive = false
    }
}

sourceSets {
    main {
        java.srcDir("../fabric-26/src/main/java")
        java.srcDir("../minecraft-client/src/main/java")
        java.srcDir("../minecraft-26/src/main/java")
        java.srcDir("../minecraft-26/26.4/src/main/java")
        java.exclude("**/ModMenuIntegration.java")
    }
}

tasks {
    processResources {
        dependsOn(":common:jar")
        from(configurations.getByName("includeResourcesInJar").map { if (it.isDirectory) it else zipTree(it) }) {
            include("assets/**")
        }
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        inputs.property("version", project.version)
        filesMatching("fabric.mod.json") {
            expand(mapOf("version" to project.version))
        }
    }

    withType<JavaCompile>().configureEach {
        options.release.set(25)
        options.encoding = "UTF-8"
    }

    jar {
        archiveFileName.set("$archivesBaseName-${project.version}.jar")
        from(rootProject.file("LICENSE")) {
            rename { "${it}_${archivesBaseName}" }
        }
    }

}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
    withSourcesJar()
}

modrinth {
    versionNumber.set("${project.version}+26.4-fabric")
    uploadFile.set(tasks.jar)
    file.set { tasks.jar.get().outputs.files.singleFile }
    gameVersions.add(minecraftVersion)
    loaders.add("fabric")
    dependencies {
        required.project("fabric-api", "yacl")
        optional.project("modmenu")
    }
}
