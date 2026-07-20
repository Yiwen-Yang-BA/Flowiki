plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.feng.suixinji"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.feng.suixinji"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // GPUImage 的 libyuv-decoder.so 未做 16KB LOAD 段对齐（触发系统兼容性警告）。
        // StickerStyler 已自建 EGL 离屏渲染 + Kotlin glReadPixels 读回，
        // 完全绕开依赖该 so 的 PixelBuffer 路径，可以安全剔除。
        jniLibs.excludes += "lib/**/libyuv-decoder.so"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.webkit:webkit:1.15.0")
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")
    // ML Kit 主体分割（DIY 贴纸抠图）。unbundled 版本，模型经 Play services 下发；
    // 设备不可用时代码侧自动回退为原图贴纸。
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    // HMS ML Kit multi-class image segmentation for Huawei sticker cutout. The model artifact
    // bundles the local 10-category model, so this path does not require AGConnect configuration.
    implementation("com.huawei.hms:ml-computer-vision-segmentation:3.17.11.301")
    implementation("com.huawei.hms:ml-computer-vision-image-segmentation-multiclass-model:3.17.11.301")
    // 待办拍照录入：ML Kit 文字识别（中文，含拉丁）本地 OCR，抽取真实计划文字。
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    // GPU 滤镜（DIY 贴纸风格化：卡通/素描/像素着色器）
    implementation("jp.co.cyberagent.android:gpuimage:2.1.0")

    // Official Android low-latency ink stack. The user explicitly accepts alpha
    // releases; alpha04 includes the latest pressure/tilt MotionEvent fixes.
    val inkVersion = "1.1.0-alpha04"
    implementation("androidx.ink:ink-brush:$inkVersion")
    implementation("androidx.ink:ink-strokes:$inkVersion")
    implementation("androidx.ink:ink-rendering:$inkVersion")
    implementation("androidx.ink:ink-authoring-compose:$inkVersion")
    implementation("androidx.ink:ink-storage:$inkVersion")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material:material-icons-extended")

    // 用户明确选择官方 Material 3 Expressive alpha，不回退稳定版。
    implementation("androidx.compose.material3:material3:1.5.0-alpha23")

    // Append-only Markdown AST parser. 1.2.9 is built with the same Kotlin 2.3.20
    // metadata as this app; only the parser is used so rendering stays Material 3 Expressive.
    implementation("io.github.huarangmeng:markdown-parser:1.2.9")
    implementation("com.squareup.okhttp3:okhttp:5.3.0")

    testImplementation("junit:junit:4.13.2")
    // 真实 org.json 实现：JVM 单元测试里 android.jar 的 org.json 只是抛异常的存根。
    testImplementation("org.json:json:20240303")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
