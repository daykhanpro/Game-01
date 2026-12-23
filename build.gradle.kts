plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.1.20"
}

// XML faýly saklanmaýar: manifest ýygnalanda şu ýerden döredilýär
val manifest = layout.buildDirectory.file("gen/AndroidManifest.xml").get().asFile
manifest.parentFile.mkdirs()
manifest.writeText("""
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <application android:label="Gijäniň çyraçysy" android:theme="@android:style/Theme.Material.NoActionBar.Fullscreen">
    <activity android:name="com.gije.oyun.MainActivity" android:exported="true" android:screenOrientation="portrait">
      <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <category android:name="android.intent.category.LAUNCHER"/>
      </intent-filter>
    </activity>
  </application>
</manifest>
""".trimIndent())

android {
    namespace = "com.gije.oyun"
    compileSdk = 36
    defaultConfig { applicationId = "com.gije.oyun"; minSdk = 30; targetSdk = 36; versionCode = 1; versionName = "1.0" }
    sourceSets["main"].manifest.srcFile(manifest)
    sourceSets["main"].java.srcDirs("src")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
