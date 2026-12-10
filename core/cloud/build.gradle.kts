import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget

plugins {
    id("daftar.kmp.library")
}

kotlin {
    // The WorkManager scheduling test runs on the emulator or a phone, like the other Android integration tests.
    extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        commonMain.dependencies {
            // The cloud contracts are the domain's; the export codec and the password-crypto facade come from core:backup.
            api(projects.core.domain)
            implementation(projects.core.backup)
            implementation(projects.core.security)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(projects.core.model)
        }
        // Desktop talks to Firestore over REST with the desktop Firebase session.
        getByName("desktopMain").dependencies {
            implementation(projects.core.account)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            // Firestore only: no Storage, Functions, Analytics or Crashlytics. App Check is installed by the app shell.
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.firestore)
            implementation(libs.koin.android)
            // Unique, network-constrained upload work. Resolves with the version Firebase already brings.
            implementation(libs.androidx.work.runtime)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.core)
            implementation(libs.androidx.test.ext.junit)
            implementation(libs.junit)
            implementation(libs.androidx.work.testing)
        }
    }
}

apply(from = rootProject.file("core/architecture-guard.gradle.kts"))
