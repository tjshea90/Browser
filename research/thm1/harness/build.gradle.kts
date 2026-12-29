import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins { kotlin("jvm") version "2.3.10" }
val repo = providers.gradleProperty("krepo").getOrElse("/home/claude/browser")
val resOut = "/home/user/work/harness/res-out"
java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11); freeCompilerArgs.addAll("-Xno-param-assertions","-Xno-call-assertions","-Xno-receiver-assertions") } }
sourceSets {
  main { java.srcDir("$resOut/java"); kotlin.srcDirs("$repo/core/src/main/kotlin","src/app","$repo/app/src/webview/kotlin","$repo/shared-android/kotlin"); resources.srcDir("$repo/core/src/main/resources") }
  test { java.srcDir("stubs"); kotlin.srcDirs("$repo/app/src/test/kotlin","$repo/core/src/test/kotlin/app/kestrel/core/look","/home/user/work/extra"); resources.srcDirs("$repo/app/src/test/resources","$resOut/testres") }
}
dependencies {
  compileOnly("org.robolectric:android-all:16-robolectric-13921718")
  testImplementation("org.robolectric:android-all:16-robolectric-13921718")
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.robolectric:robolectric:4.14.1") { exclude(group = "androidx.test"); exclude(group = "androidx.test.espresso") }
}
tasks.withType<Test>().configureEach {
  workingDir = file("$repo/app")
  jvmArgs("-Xmx2g")
  maxParallelForks = 3
  systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
  systemProperty("robolectric.dependency.repo.id", "central")
  listOf("shots","shotlook").forEach { k -> System.getProperty(k)?.let { systemProperty(k, it) } }
  testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
