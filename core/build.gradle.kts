plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.2.0")
}

// WelcomeTourTest compara el recorrido de bienvenida con las pantallas: si cambian, hay que volver a pasar las pruebas
tasks.test {
    inputs.dir("../app/src/main/java/com/pianopro/app/ui").withPathSensitivity(PathSensitivity.RELATIVE)
}
