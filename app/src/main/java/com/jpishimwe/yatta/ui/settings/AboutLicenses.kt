package com.jpishimwe.yatta.ui.settings

/**
 * One third-party license bundled at repo-root `licenses/` and packaged into the APK's assets
 * (see `app/build.gradle.kts`'s `sourceSets { getByName("main") { ... } }`). [assetFileName] must
 * match the corresponding filename under `licenses/` exactly — case-sensitive on the packaged
 * assets zip even though the dev filesystem may not be — since it's read back via
 * `context.assets.open(assetFileName)` ([AboutLicensesViewModel]).
 */
data class BundledLicense(
    val title: String,
    val spdxId: String,
    val assetFileName: String,
)

/**
 * "Licenses" means the three files already committed at `licenses/` — the only third-party assets
 * actually redistributed as raw files in the APK (fonts, icon paths) — not a full enumerated list
 * of every Gradle dependency's OSS license (docs/dependencies.md's Vendored Assets table is the
 * source of truth this list mirrors; a fourth vendored license needs adding here too, or it
 * packages into the APK without ever appearing on the Licenses screen).
 */
val BUNDLED_LICENSES =
    listOf(
        BundledLicense(
            title = "Bricolage Grotesque",
            spdxId = "OFL-1.1",
            assetFileName = "bricolage-grotesque-OFL.txt",
        ),
        BundledLicense(
            title = "Hanken Grotesk",
            spdxId = "OFL-1.1",
            assetFileName = "hanken-grotesque-OFL.txt",
        ),
        BundledLicense(
            title = "Phosphor Icons",
            spdxId = "MIT",
            assetFileName = "phosphor-icons-MIT.txt",
        ),
    )
