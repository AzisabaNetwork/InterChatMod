java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

val platforms = listOf(
    "windows-x86_64", "windows-aarch64",
    "macos-x86_64", "macos-aarch64",
    "linux-x86_64", "linux-aarch64", "linux-aarch32",
)

dependencies {
    api(project(":common"))
    implementation("org.bouncycastle:bcmls-jdk18on:1.87")
    implementation("dev.onvoid.webrtc:webrtc-java:1.0.2") { isTransitive = false }
    platforms.forEach { platform ->
        runtimeOnly("dev.onvoid.webrtc:webrtc-java:1.0.2:$platform") { isTransitive = false }
    }
    testImplementation("junit:junit:4.13.2")
}
