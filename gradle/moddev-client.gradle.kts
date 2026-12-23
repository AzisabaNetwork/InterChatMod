val common = evaluationDependsOn(":common")
val voice = evaluationDependsOn(":voice")
val adventureVersion = property("adventureVersion")
val webrtcVersion = property("webrtcVersion")
val bcVersion = property("bcVersion")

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
        "org.java-websocket:Java-WebSocket:1.5.4",
        "org.bouncycastle:bcmls-jdk18on:$bcVersion",
        "org.bouncycastle:bcpkix-jdk18on:$bcVersion",
        "org.bouncycastle:bcutil-jdk18on:$bcVersion",
        "org.bouncycastle:bcprov-jdk18on:$bcVersion",
        "dev.onvoid.webrtc:webrtc-java:$webrtcVersion",
    ).forEach { add("jarJar", it) }
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("InterChatMod-${project.name}")
    from(rootProject.file("LICENSE"))
    from(common.extensions.getByType<SourceSetContainer>()["main"].output)
    from(voice.extensions.getByType<SourceSetContainer>()["main"].output)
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
