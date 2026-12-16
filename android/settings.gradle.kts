// Where Gradle downloads from: Google's Maven and Maven Central, nothing else.
// - Maven Central sometimes refuses a GitHub runner (it limits busy addresses). Google's mirror
//   of Maven Central is the fallback: it serves the very same files, and
//   gradle/verification-metadata.xml checks every file's checksum whichever server sent it.
// - The Gradle Plugin Portal is left out on purpose: it serves its own copy of the Kotlin
//   plugin's marker POM with a different checksum, so verification failed whenever Gradle
//   fell back to it.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
        }
    }
}
rootProject.name = "rasayel"
include(":app")
