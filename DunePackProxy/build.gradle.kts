plugins { java }
group = "com.dunerealms"
version = "1.0.0"
repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.opencollab.dev/main/")
}
dependencies {
    compileOnly("com.velocitypowered:velocity-api:3.4.0-SNAPSHOT")
    annotationProcessor("com.velocitypowered:velocity-api:3.4.0-SNAPSHOT")
    compileOnly("org.geysermc.floodgate:api:2.2.5-SNAPSHOT")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(21)) }
sourceSets.main { java.srcDir("../pack-session-common/src/main/java") }
tasks.jar { archiveFileName.set("DunePackProxy.jar") }

sourceSets.main { java.srcDir("../DuneStaff/src/shared/java") }
dependencies { compileOnly("com.google.code.gson:gson:2.11.0") }
