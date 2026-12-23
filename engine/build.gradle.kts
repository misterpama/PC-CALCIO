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
    providers.gradleProperty("referenceFixture").orNull?.let {
        systemProperty("pcCalcio.referenceFixture", rootProject.file(it).path)
    }
    providers.gradleProperty("seasonReferenceFixture").orNull?.let {
        systemProperty("pcCalcio.seasonReferenceFixture", rootProject.file(it).path)
    }
    providers.gradleProperty("tacticReferenceFixture").orNull?.let {
        systemProperty("pcCalcio.tacticReferenceFixture", rootProject.file(it).path)
    }
}
