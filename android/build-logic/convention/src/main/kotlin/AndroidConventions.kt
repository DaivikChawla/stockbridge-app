import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

internal val StockbridgeJava = JavaVersion.VERSION_17

/** SDK levels, Java level and lint rules shared by every Android module. */
internal fun Project.configureApplication(extension: ApplicationExtension) {
    extension.apply {
        compileSdk = libs.version("compileSdk").toInt()
        compileSdkMinor = libs.version("compileSdkMinor").toInt()
        defaultConfig {
            minSdk = libs.version("minSdk").toInt()
            targetSdk = libs.version("targetSdk").toInt()
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compileOptions {
            sourceCompatibility = StockbridgeJava
            targetCompatibility = StockbridgeJava
        }
        lint {
            abortOnError = true
            warningsAsErrors = false
            checkDependencies = true
            lintConfig = rootProject.file("lint.xml")
        }
        testOptions.unitTests.isReturnDefaultValues = true
    }
    configureKotlin()
}

internal fun Project.configureLibrary(extension: LibraryExtension) {
    extension.apply {
        compileSdk = libs.version("compileSdk").toInt()
        compileSdkMinor = libs.version("compileSdkMinor").toInt()
        defaultConfig {
            minSdk = libs.version("minSdk").toInt()
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compileOptions {
            sourceCompatibility = StockbridgeJava
            targetCompatibility = StockbridgeJava
        }
        lint {
            abortOnError = true
            warningsAsErrors = false
            lintConfig = rootProject.file("lint.xml")
        }
        testOptions.unitTests.isReturnDefaultValues = true
    }
    configureKotlin()
}

private fun Project.configureKotlin() {
    extensions.configure<KotlinAndroidProjectExtension> {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
        }
    }
}
