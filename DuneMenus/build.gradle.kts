import java.security.MessageDigest
plugins { java }
group = "com.dunerealms"
version = "2.0.10-housecompact1"
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.opencollab.dev/main/")
}
dependencies {
    compileOnly(project(":JarvisConnector"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("org.mockito:mockito-core:5.15.2")
    testImplementation("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    testImplementation(project(":JarvisConnector"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")   // same coordinates as DunerealmsGUI
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(21)) }
tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.jar { archiveFileName.set("DuneMenus.jar") }
tasks.processResources { inputs.property("pluginVersion",project.version.toString()); filesMatching("plugin.yml") { expand("version" to project.version) } }

tasks.test { useJUnitPlatform() }

// Optional, reproducible verification against the privately supplied, pinned MCGUI runtime.
// The third-party JAR is never bundled or committed.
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
    mainClass.set("com.dunerealms.menus.RendererVerification")
    jvmArgs("-Djava.awt.headless=true")
    args(providers.gradleProperty("rendererOutput").getOrElse(layout.buildDirectory.dir("renderer-verification").get().asFile.absolutePath))
}

// Reuse committed central artwork. No network requests occur when a menu opens.
tasks.processResources {
    from("../network/resource-pack/vanilla-art/overlay") { into("menu-art/pack") }
    from("../network/resource-pack/central/overlay") {
        into("menu-art/pack")
        include("assets/dunerealms/items/**", "assets/dunerealms/models/**", "assets/dunerealms/textures/**")
        // These Arrakis gameplay models are delivered by the server pack.
        for (item in listOf("crysknife", "maker_tooth", "wrench")) {
            exclude("assets/dunerealms/items/$item.json", "assets/dunerealms/models/item/$item.json",
                "assets/dunerealms/textures/item/$item.png")
        }
        exclude("assets/dunerealms/items/dune_beacon.json", "assets/dunerealms/models/item/dune_beacon.json",
            "assets/dunerealms/models/block/dune_beacon.json", "assets/dunerealms/textures/block/dune_beacon_*.png")
        exclude("assets/dunerealms/items/ender_chest.json", "assets/dunerealms/models/item/ender_chest.json",
            "assets/dunerealms/models/block/ender_chest.json", "assets/dunerealms/models/block/ender_chest_barrel_display.json",
            "assets/dunerealms/items/ender_chest_barrel_display.json", "assets/dunerealms/textures/block/ender_chest_*.png")
        for (tier in 1..3) {
            for (model in listOf("speed_hopper_$tier", "speed_hopper_${tier}_side")) {
                exclude("assets/dunerealms/items/$model.json", "assets/dunerealms/models/item/$model.json",
                    "assets/dunerealms/models/block/$model.json")
            }
            exclude("assets/dunerealms/textures/block/speed_hopper_$tier.png")
        }
    }
}
