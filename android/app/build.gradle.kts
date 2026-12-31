plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.oneeone.intent"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.oneeone.intent"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("boolean", "HTTP_CLOUD_ENABLED", "false")
        buildConfigField("String", "HTTP_CLOUD_BASE_URL", "\"http://10.0.2.2:8080\"")
    }

    buildTypes {
        create("httpDebug") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".http"
            versionNameSuffix = "-http"
            matchingFallbacks += listOf("debug")
            buildConfigField("boolean", "HTTP_CLOUD_ENABLED", "true")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    testBuildType = providers.gradleProperty("intent.testBuildType").orElse("debug").get()
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":feature:common"))
    implementation(project(":core:rule"))
    implementation(project(":core:decision"))
    implementation(project(":core:safety"))
    implementation(project(":core:notification"))
    implementation(project(":core:processing"))
    implementation(project(":core:system"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:health"))
    implementation(project(":feature:rules"))
    implementation(project(":feature:inbox"))

    implementation(libs.androidx.core.ktx)
    // 数据层实现用 Room，但 core:data 只声明了 implementation，app 侧装配时需要自带运行时
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    add("httpDebugImplementation", libs.androidx.compose.ui.tooling)
    add("httpDebugImplementation", "androidx.compose.ui:ui-test-manifest")
}
