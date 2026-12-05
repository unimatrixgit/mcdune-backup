plugins { java }
group = "com.dunerealms"
version = "1.1.41-house1"
repositories { mavenCentral(); maven("https://repo.papermc.io/repository/maven-public/"); maven("https://repo.opencollab.dev/main/") }
dependencies {
 compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
 compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
 testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
 testImplementation("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
 testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(21)) }
tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.test { useJUnitPlatform() }
tasks.jar { archiveFileName.set("DunerealmsGUI.jar") }

sourceSets.main { java.srcDirs("../citizens-common/src/main/java", "../pack-session-common/src/main/java") }
tasks.processResources {
    from(rootProject.file("../network/content-assets/cookbook/spice-crafting.json"))
}
