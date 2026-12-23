plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    val openingData = rootProject.file("app/src/main/assets/seasons/1994-95.json")
    inputs.file(openingData)
    systemProperty("pcCalcio.openingData", openingData.path)
    for (property in listOf("referenceFixture", "seasonReferenceFixture", "tacticReferenceFixture", "careerReferenceFixture")) {
        providers.gradleProperty(property).orNull?.let {
            val fixture = rootProject.file(it)
            systemProperty("pcCalcio.$property", fixture.path)
            inputs.file(fixture)
        }
    }
}
