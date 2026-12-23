plugins {
    id("fabric-loom") version "1.14-SNAPSHOT"
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

val minecraftVersion = "1.20.6"
val yarnMappings = "1.20.6+build.3"
val loaderVersion = "0.19.1"
val fabricVersion = "0.100.8+1.20.6"
val archivesBaseName = "InterChatMod-${project.name}"
val adventureVersion = project.property("adventureVersion")
val webrtcVersion = project.property("webrtcVersion")
val bcVersion = project.property("bcVersion")

repositories {
    // Add repositories to retrieve artifacts from in here.
    // You should only use this when depending on other mods because
    // Loom adds the essential maven repositories to download Minecraft and libraries from automatically.
    // See https://docs.gradle.org/current/userguide/declaring_repositories.html
    // for more information about repositories.
    maven { url = uri("https://maven.wispforest.io") }
    maven("https://maven.terraformersmc.com/releases/") {
        content { includeModule("com.terraformersmc", "modmenu") }
    }
}

dependencies {
    // To change the versions see the gradle.properties file
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings("net.fabricmc:yarn:$yarnMappings:v2")
    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")

    // Fabric API. This is technically optional, but you probably want it anyway.
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricVersion")

    modImplementation("io.wispforest:owo-lib:0.12.9+1.20.5")
    modImplementation("com.terraformersmc:modmenu:10.0.0")
    annotationProcessor("io.wispforest:owo-lib:0.12.9+1.20.5")

    // Uncomment the following line to enable the deprecated Fabric API modules.
    // These are included in the Fabric API production distribution and allow you to update your mod to the latest modules at a later more convenient time.

    // modImplementation "net.fabricmc.fabric-api:fabric-api-deprecated:${project.fabric_version}"
    include(implementation(project(":common"))!!)
    include(implementation(project(":voice"))!!)
    include("net.kyori:adventure-api:$adventureVersion")
    include("net.kyori:adventure-key:$adventureVersion")
    include("net.kyori:examination-api:1.3.0")
    include("net.kyori:examination-string:1.3.0")
    include("net.kyori:adventure-text-serializer-legacy:$adventureVersion")
    include("net.kyori:adventure-text-serializer-json:$adventureVersion")
    include("net.kyori:adventure-text-serializer-gson:$adventureVersion")
    include("net.kyori:option:1.1.0")
    include("org.java-websocket:Java-WebSocket:1.5.4")
    include("org.bouncycastle:bcmls-jdk18on:$bcVersion")
    include("org.bouncycastle:bcpkix-jdk18on:$bcVersion")
    include("org.bouncycastle:bcutil-jdk18on:$bcVersion")
    include("org.bouncycastle:bcprov-jdk18on:$bcVersion")
    include("dev.onvoid.webrtc:webrtc-java:$webrtcVersion")

    val includeResourcesInJar = configurations.create("includeResourcesInJar") {
        isCanBeResolved = true
        isCanBeConsumed = false
    }
    includeResourcesInJar(project(":common")) {
        isTransitive = false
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

    compileJava {
        options.encoding = "UTF-8"
    }

    remapJar {
        archiveFileName.set("$archivesBaseName-${project.version}.jar")
        from("LICENSE") {
            rename { "${it}_${archivesBaseName}"}
        }
    }

    remapSourcesJar {
        archiveFileName.set("$archivesBaseName-${project.version}-sources.jar")
        from("LICENSE") {
            rename { "${it}_${archivesBaseName}"}
        }
    }
}

java {
    // Loom will automatically attach sourcesJar to a RemapSourcesJar task and to the "build" task
    // if it is present.
    // If you remove this line, sources will not be generated.
    withSourcesJar()
}

modrinth {
    versionNumber.set("${project.version}+1.20.6-fabric")
    uploadFile.set(tasks.remapJar)
    file.set { tasks.remapJar.get().outputs.files.singleFile }
    gameVersions.addAll("1.20.6")
    loaders.add("fabric")
    dependencies {
        required.project("fabric-api", "owo-lib")
        optional.project("modmenu")
    }
}

sourceSets.main {
    java.srcDir("../fabric-1/src/main/java")
    java.srcDir("../fabric-1/modern-ui/src/main/java")
}
