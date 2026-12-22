rootProject.name = "InterChatMod"

pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
        maven("https://maven.neoforged.net/releases")
        mavenCentral()
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version("1.0.0")
}

include("common")
include("voice")
include("fabric-26.1.2")
include("fabric-26.2")
include("fabric-26.3")
include("fabric-26.4")
include("fabric-1.21.11")
//include("fabric-1.21.8")
//include("fabric-1.21")
include("fabric-1.20")
include("fabric-1.19")
include("fabric-1.18")
include("fabric-1.17")
include("fabric-1.16")
include("neoforge-26.2")
include("neoforge-26.3")
include("neoforge-26.4")
include("neoforge-1.21.1")
include("forge-1.20.1")
