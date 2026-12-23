plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    for (property in listOf("referenceFixture", "seasonReferenceFixture", "tacticReferenceFixture", "careerReferenceFixture")) {
        providers.gradleProperty(property).orNull?.let {
            val fixture = rootProject.file(it)
            systemProperty("pcCalcio.$property", fixture.path)
            inputs.file(fixture)
        }
    }
}
