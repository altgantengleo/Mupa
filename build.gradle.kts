// R8 9.5.29 bawaan AGP 9.5.3 merusak fungsi yang sangat besar, sampai APK rilis langsung tertutup saat dibuka.
// Gradle memakai versi yang terbaru, jadi blok ini boleh dihapus saat AGP sudah membawa 9.5.39 atau lebih baru.
buildscript {
    dependencies {
        classpath(libs.r8)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
