import org.gradle.api.publish.PublishingExtension

val publishedProjectPath = ":producer-text-layoutlib"
val publicationGroup = "dev.tonholo.ssrcompose"
val publicationFolder = "layoutlib-publication"

allprojects {
    if (path == publishedProjectPath) {
        apply(plugin = "maven-publish")
        group = publicationGroup
        afterEvaluate {
            extensions.configure<PublishingExtension> {
                repositories.maven {
                    name = "sample"
                    url = rootProject.layout.buildDirectory.dir(publicationFolder).get().asFile.toURI()
                }
            }
        }
    }
}
