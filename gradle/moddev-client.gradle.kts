val common = evaluationDependsOn(":common")
val adventureVersion = property("adventureVersion")

dependencies {
    add("implementation", common)
    listOf(
        "net.kyori:adventure-api:$adventureVersion",
        "net.kyori:adventure-key:$adventureVersion",
        "net.kyori:adventure-text-serializer-gson:$adventureVersion",
        "net.kyori:adventure-text-serializer-json:$adventureVersion",
        "net.kyori:adventure-text-serializer-legacy:$adventureVersion",
        "net.kyori:option:1.1.0",
        "net.kyori:examination-api:1.3.0",
        "net.kyori:examination-string:1.3.0",
        "org.java-websocket:Java-WebSocket:1.5.4"
    ).forEach { add("jarJar", it) }
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("InterChatMod-${project.name}")
    from(rootProject.file("LICENSE"))
    from(common.extensions.getByType<SourceSetContainer>()["main"].output)
}

tasks.named<ProcessResources>("processResources") {
    from(common.file("src/main/resources/assets/interchatmod/icon.png")) {
        rename { "interchatmod.png" }
    }
    val minecraftVersion = project.name.substringAfter('-')
    inputs.property("version", project.version)
    inputs.property("minecraftVersion", minecraftVersion)
    filesMatching(listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml")) {
        expand(mapOf("version" to project.version, "minecraftVersion" to minecraftVersion))
    }
}
