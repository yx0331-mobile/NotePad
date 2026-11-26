plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.android.notepad"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.android.notepad"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // NotePad 原工程为纯 Android 框架代码，不使用任何第三方依赖
}
