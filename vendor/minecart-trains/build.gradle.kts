plugins { java }

group = "me.fridtjof"
version = "1.4.3-dune1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.8-R0.1-SNAPSHOT")
    compileOnly(files(providers.gradleProperty("puddingJar").get()))
}

val railSource = file(providers.gradleProperty("railsSource").get())
sourceSets.main {
    java.setSrcDirs(listOf(railSource.resolve("src/main/java")))
    resources.setSrcDirs(listOf(railSource.resolve("src/main/resources")))
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(21)) }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
tasks.processResources {
    filesMatching("plugin.yml") {
        filter { line -> line.replace("${'$'}{project.version}", project.version.toString()) }
    }
}
tasks.jar {
    archiveFileName.set("MinecartTrains-1.4.3-dune1.jar")
    from(railSource.resolve("LICENSE")) { into("META-INF") }
}
