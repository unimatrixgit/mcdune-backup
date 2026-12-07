import java.security.MessageDigest
plugins { java }
group = "com.dunerealms"
version = "1.1.41-house1"
repositories { mavenCentral(); maven("https://repo.papermc.io/repository/maven-public/"); maven("https://repo.opencollab.dev/main/") }
dependencies {
 compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
 compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
 testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
 testImplementation("org.mockito:mockito-core:5.15.2")
 testImplementation("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
 testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(21)) }
tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.test { useJUnitPlatform() }
val mockitoAgent by configurations.creating
dependencies { mockitoAgent("org.mockito:mockito-core:5.15.2") { isTransitive = false } }
tasks.test { jvmArgs("-javaagent:${mockitoAgent.singleFile.absolutePath}") }
tasks.jar { archiveFileName.set("DunerealmsGUI.jar") }

sourceSets.main { java.srcDirs("../citizens-common/src/main/java", "../pack-session-common/src/main/java") }
tasks.processResources {
    from(rootProject.file("../network/content-assets/cookbook/spice-crafting.json"))
    from(rootProject.file("../network/content-assets/cookbook/regional-cooking.json"))
}

val mcguiRuntime = providers.gradleProperty("mcguiRuntime")
val rendererRuntimeFiles = mcguiRuntime.map { files(it) }.getOrElse(files())
val rendererTest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + rendererRuntimeFiles
    runtimeClasspath += sourceSets.main.get().output + rendererRuntimeFiles
}
val verifyRendererRuntime by tasks.registering {
    doLast {
        require(mcguiRuntime.isPresent) { "Supply -PmcguiRuntime=<existing MCGUI-0.8.6.jar>" }
        val jar = file(mcguiRuntime.get())
        require(jar.isFile) { "MCGUI runtime file not found" }
        val hash = MessageDigest.getInstance("SHA-256").digest(jar.readBytes()).joinToString("") { "%02x".format(it) }
        require(hash == "69a454291cc27c36cdbc680bfbde245a90a3913de53cc1591c502a5a49124300") { "MCGUI runtime differs from reviewed test input" }
        logger.lifecycle("Renderer verification: MCGUI0.8.6 SHA-256 {}", hash)
    }
}
tasks.named(rendererTest.compileJavaTaskName) { dependsOn(verifyRendererRuntime) }
tasks.register<JavaExec>("verifyMenuRenderer") {
    dependsOn(rendererTest.classesTaskName)
    classpath = rendererTest.runtimeClasspath
    mainClass.set("com.dunerealms.gui.CompactRendererVerification")
    jvmArgs("-Djava.awt.headless=true")
    args(providers.gradleProperty("rendererOutput").getOrElse(layout.buildDirectory.dir("renderer-verification").get().asFile.absolutePath))
}
