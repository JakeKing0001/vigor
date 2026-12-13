plugins {
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}

// Windows keeps paths under 260 characters: build outside the (deep) project folder.
allprojects {
    layout.buildDirectory.set(file("${System.getProperty("user.home")}/.vigor-build/${project.name}"))
}
