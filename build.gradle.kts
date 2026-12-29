import com.diffplug.gradle.spotless.SpotlessExtension
import com.diffplug.spotless.FormatterFunc
import com.github.javaparser.JavaParser
import com.github.javaparser.JavaToken
import com.github.javaparser.ParserConfiguration
import com.github.javaparser.ast.body.RecordDeclaration
import java.io.Serializable

buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("com.github.javaparser:javaparser-core:3.27.1") }
}

plugins {
    base
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
    alias(libs.plugins.spotless) apply false
}

val javaVersion = libs.versions.java.get().toInt()
val springBootBom = libs.spring.boot.bom

// AOSP does not offer a separate indent for record headers. Only replace whitespace
// at component boundaries, leaving commas inside annotations and generic types alone.
class RecordHeaders : FormatterFunc, Serializable {
    override fun apply(input: String): String {
        if ("record " !in input) return input
        val config = ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21)
        val parsed = JavaParser(config).parse(input)
        check(parsed.isSuccessful) { parsed.problems.joinToString("\n") }
        val unit = parsed.result.get()
        val request = unit.packageDeclaration.map { it.nameAsString.endsWith(".dto.request") }.orElse(false)

        for (record in unit.findAll(RecordDeclaration::class.java)) {
            if (record.parameters.isEmpty()) continue
            val indent = " ".repeat(record.begin.get().column - 1)
            val componentIndent = indent + "    "
            for (component in record.parameters) {
                if (request) {
                    component.annotations.forEach { newlineBefore(it.tokenRange.get().begin, componentIndent) }
                }
                val start = if (request) component.type else component
                newlineBefore(start.tokenRange.get().begin, componentIndent)
            }
            val last = record.parameters.last().tokenRange.get().end
            val close = generateSequence(last) { it.nextToken.orElse(null) }.first { it.text == ")" }
            newlineBefore(close, indent)
        }
        return unit.tokenRange.get().toString()
    }

    private fun newlineBefore(token: JavaToken, indent: String) {
        while (token.previousToken.get().category.isWhitespace) {
            token.previousToken.get().deleteToken()
        }
        token.text = "\n" + indent + token.text
    }
}

// ":common" is only a directory, so configure projects with a build script.
configure(subprojects.filter { it.buildFile.isFile }) {
    apply(plugin = "java")
    apply(plugin = "com.diffplug.spotless")

    group = "com.ducami"

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-parameters")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    extensions.configure<SpotlessExtension> {
        java {
            target("src/**/*.java")
            googleJavaFormat().aosp()
            removeUnusedImports()
            if (project.name != "dukkaebi-contracts") {
                bumpThisNumberIfACustomStepChanges(1)
                custom("recordHeaders", RecordHeaders())
            }
            endWithNewline()
        }
    }
}

// Shared setup for the library modules.
configure(subprojects.filter { it.path.startsWith(":common:") }) {
    apply(plugin = "java-library")
    dependencies {
        if (project.name.startsWith("common-")) {
            "api"(platform(springBootBom))
            "annotationProcessor"(platform(springBootBom))
            "testImplementation"("org.springframework.boot:spring-boot-starter-test")
        } else {
            "testImplementation"(platform(springBootBom))
            "testImplementation"("org.junit.jupiter:junit-jupiter")
        }
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }
}
