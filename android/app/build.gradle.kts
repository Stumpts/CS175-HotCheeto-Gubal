import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val apiBaseUrl = localProperties
    .getProperty("API_BASE_URL", "http://10.0.2.2:8080")
    .trim()
    .trimEnd('/')

fun detectHostLanIp(): String {
    try {
        DatagramSocket().use { socket ->
            socket.connect(InetAddress.getByName("8.8.8.8"), 10002)
            val addr = socket.localAddress
            if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                return addr.hostAddress.orEmpty()
            }
        }
    } catch (_: Exception) {
    }
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
            for (addr in iface.inetAddresses.toList()) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    return addr.hostAddress.orEmpty()
                }
            }
        }
    } catch (_: Exception) {
    }
    return ""
}

val apiPort = runCatching { URI.create(apiBaseUrl).port }.getOrDefault(-1).let { if (it > 0) it else 8080 }
val hostLanIp = detectHostLanIp()
val lanBaseUrl = if (hostLanIp.isNotEmpty()) "http://$hostLanIp:$apiPort" else ""

android {
    namespace = "com.example.hclibrary"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.hclibrary"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "LAN_BASE_URL", "\"$lanBaseUrl\"")
    }

    buildFeatures {
        buildConfig = true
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
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}