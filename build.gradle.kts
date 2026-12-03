/**
 * PoetWrite - A Poetry Writing Application
 * Copyright (C) 2026 Ahmed El-Hajjar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

// Build files go outside the project folder. My source lies in a OneDrive
// folder, and it hates having lots of files being deleted at once. Comment
// this out to build into ./build as usual.
//
// If the old PoetWrite project is still around with the same line active,
// both projects share ~/build/PoetWrite. Give one of them another folder
// name first.
allprojects {
    layout.buildDirectory.set(file("${System.getProperty("user.home")}/build/${rootProject.name}/${project.name}"))
}

plugins {
    java
    application
    id("com.gradleup.shadow") version "9.5.1"
}

group = "net.cdahmedeh.poetwrite"
version = "0.11.2"

val mainClassName = "net.cdahmedeh.poetwrite.app.PoetWriteApp"

application {
    mainClass.set(mainClassName)
}

repositories {
    mavenCentral()
}

// Compiles for Java 21 on whatever JDK runs Gradle (GraalVM 25 included).
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}

dependencies {
    // User Interface
    implementation("com.formdev:flatlaf:3.7")
    implementation("com.formdev:flatlaf-extras:3.7")
    implementation("com.fifesoft:rsyntaxtextarea:3.6.1")

    // Language: part-of-speech tagging (GPLv3)
    implementation("org.rednoise:rita:2.8.21")

    // Testing
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = mainClassName
    }
}

// ./gradlew shadowJar -> build/libs/poetwrite.jar, runnable with java -jar.
tasks.shadowJar {
    archiveBaseName.set("poetwrite")
    archiveClassifier.set("")
    archiveVersion.set("")

    manifest {
        attributes["Main-Class"] = mainClassName
    }
}
