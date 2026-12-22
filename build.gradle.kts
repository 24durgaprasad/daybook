plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20" apply false
}

// Kotlin reads "!" in a path as "inside a jar", so build elsewhere if the checkout has one.
if ("!" in rootDir.path) {
    val out = File(System.getProperty("user.home"), ".cache/daybook-build/${rootDir.path.hashCode().toUInt()}")
    allprojects { layout.buildDirectory.set(File(out, name)) }
}
