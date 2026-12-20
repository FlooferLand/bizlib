import org.gradle.kotlin.dsl.sourceSets

group = "com.flooferland"
version = "1.0.3"

plugins {
    kotlin("jvm")
    id("io.kotest")
    antlr
    `maven-publish`
}

fun dep(name: String) = (project.property(name) as? String)!!
dependencies {
    // https://mvnrepository.com/artifact/org.antlr/antlr4
    antlr("org.antlr:antlr4:${dep("antlr")}")

    // JNA
    implementation("net.java.dev.jna:jna:${dep("jna")}")

    // Kotlin / Kotest
    val kotest = dep("kotest")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:${dep("kotlin_serialization")}")
    testImplementation("io.kotest:kotest-runner-junit5-jvm:$kotest")
    testImplementation("io.kotest:kotest-framework-engine:$kotest")
    testImplementation("io.kotest:kotest-assertions-core:$kotest")
}
tasks.generateGrammarSource {
    arguments = listOf("-visitor")
    packageName = "com.flooferland.bizlib.bits.generated"
}

tasks.compileKotlin {
    dependsOn(tasks.generateGrammarSource)
}
tasks.compileTestKotlin {
    dependsOn(tasks.generateTestGrammarSource)
}

sourceSets {
    create("antlr")
    main {
        resources {
            srcDir("build/generated/resources")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

val buildBitchartFiles = tasks.register<BitchartGeneratorTask>("buildBitchartFiles") {
    description = "Builds and compiles bitmap files from CSV"
    bitchartDir.set(layout.projectDirectory.dir("src/main/resources/bitcharts"))
    bitchartsGeneratedDir.set(layout.buildDirectory.dir("generated/resources/bitcharts"))
    sourceGeneratedDir.set(layout.buildDirectory.dir("generated/kotlin/main"))
}

sourceSets.main {
    kotlin.srcDir(buildBitchartFiles.map { it.sourceGeneratedDir })
    resources.srcDir(buildBitchartFiles.map { it.bitchartsGeneratedDir })
}

tasks.test {
    useJUnitPlatform()
    minHeapSize = "4G"
    maxHeapSize = "6G"
    testLogging {
        showStandardStreams = true
        events()
    }
}

publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/FlooferLand/bizlib")
            credentials {
                username = System.getenv("USERNAME")
                password = System.getenv("PASSWORD")
            }
        }
    }
    publications {
        register<MavenPublication>("gpr") {
            from(components["java"])
        }
    }
}