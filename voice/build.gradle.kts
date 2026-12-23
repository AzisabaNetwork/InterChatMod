java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

val webrtcVersion = project.property("webrtcVersion")
val bcVersion = project.property("bcVersion")

dependencies {
    api(project(":common"))
    implementation("org.bouncycastle:bcmls-jdk18on:$bcVersion")
    implementation("dev.onvoid.webrtc:webrtc-java:$webrtcVersion") { isTransitive = false }
    testImplementation("junit:junit:4.13.2")
}
