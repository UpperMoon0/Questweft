# Questweft 0.0.1 packaged build check

This local verification covers 22 MIT preview JARs. All five Core binaries and 17 integrations passed the [read-only controller check](https://github.com/UpperMoon0/NsTut-CICD/blob/b09e90fed7c9fa99239a790ecbe73b518d055bc0/jenkins/artifacts/check_questweft_jars.py). A second pass at [68533823](https://github.com/UpperMoon0/NsTut-CICD/blob/68533823cbc0db33bb75295f4a151facbe82e586/jenkins/artifacts/questweft_maven.py) checked entry constructors, ZIP member integrity and runtime annotations. Both revisions returned the same 22 SHA-256 values on the stable set and on the five Core JARs paired with the 17 candidate-built integrations.

The [binary ledger](packaged-0.0.1.csv) records the exact Maven coordinates, SHA-256 values and test counts. These results cover the revisions below. They establish neither public Maven availability nor in-game compatibility with arbitrary packs.

## Packaged task labels

The English language files in the JARs matched their source files byte for byte. The [task index](task-index.md) lists the labels by port. Counts include optional tasks such as Mekanism Generators readings. A dash means there is no build for that combination.

| Target | Core | Create | Mekanism | AE2 | Refined Storage | Total |
|---|---:|---:|---:|---:|---:|---:|
| Forge 1.12.2 | 16 | 24 | 58 | 32 | 27 | 157 |
| Forge 1.16.5 | 15 | 36 | 81 | 34 | 33 | 199 |
| Forge 1.20.1 | 16 | 55 | 94 | 40 | 36 | 241 |
| NeoForge 1.21.1 | 17 | 49 | 76 | 36 | 33 | 211 |
| NeoForge 26.1.2 | 17 | — | — | — | 33 | 50 |

The later [AE2 Forge 1.16.5 update](https://github.com/UpperMoon0/Questweft-AE2/commit/a6a0811) added `external_targets`. The source catalog therefore shows 35 AE2 labels on that port. The JAR identified below contains 34.

The 32 Forge 1.12.2 AE2 labels include both fluid bus directions. The Forge 1.20.1 AE2 total includes `peak_channel_percent`. The Create total on that port includes seven additional output, pumping and kinetic network labels. The Forge 1.12.2 Mekanism count includes `transporter_insertions`.

## Source snapshot

| Project | Revision identifying the packaged inputs |
|---|---|
| Core | `9822a86a5e3b987230e9245530b295babdfb7b6a` |
| Create | `a5fd26b06d67de0f92306cfcc6eb123ee2886b0a` |
| Mekanism | `4068744ff93a0b4c591c0f45f51ea4aeef2f9af2` |
| AE2 | `784d47ddd43a87581c2bc40d138580603c69f2f1` |
| Refined Storage | `e742940992bb3ece76356a9575bb5efe315ee697` |

The clean build used one Core JAR per target, staged byte for byte under both `0.0.1` and `0.0.1-candidate.9822a86a5e3b987230e9245530b295babdfb7b6a` in separate file repositories. Only the candidate Core POM coordinate and file paths changed.

## Matching Core APIs

The NeoForge adapters require the matching Core API. A preliminary run with older Core `7d4a857` failed to compile updated Create and Refined Storage sources. The Core revision in this ledger supplies `Processing.registerWithoutRecipe` and `Metrics.MultiProbe`. Different preview binaries can all identify as 0.0.1, so compare the staged Core SHA-256 as well as the version.

## Verification scope

The 858 labels above count each build separately. Optional providers may leave some tasks unavailable at runtime.

Each of the 17 consumers ran a clean Gradle build and generated a POM against each pin. The integration version stayed at 0.0.1. Each pair produced identical runtime JARs. The CSV counts the final JUnit XML reports once per target, covering 664 tests with no failures, errors or skips.

The [controller runtime check](https://github.com/UpperMoon0/NsTut-CICD/blob/b09e90fed7c9fa99239a790ecbe73b518d055bc0/jenkins/library/resources/minecraft-mods/questweft-runtime.gradle) checked compile, runtime, Java compilation and test classpaths for a single provider of the Core classes. ForgeGradle remapped each staged release binary. Its input hash matched the original. NeoForge used the original bytes. Each classpath column records the shared compile and runtime SHA-256 for that pin. Core rows have no upstream Core dependency.

The local audit also checked reobfuscated Minecraft calls, loader metadata, MIT licenses, 256 × 256 logos and stable or candidate POM dependencies. Create and Mekanism on Forge 1.20.1 both resolved MixinExtras 0.4.1 at runtime. Create supplies it through the upstream mod and Questweft Mekanism embeds it.

## Repeat the checks

Follow the [staging guide](api.md). For each integration run `clean build generatePomFileForModPublication verifyCoreRuntime verifyQuestweftRuntime` with Core’s `tools/consumer.init.gradle` and the controller’s `jenkins/library/resources/minecraft-mods/questweft-runtime.gradle` as init scripts, the file repository in `-PquestweftMaven`, one of the two pins above in `-Pcore_version` and the ledger’s `core_sha256` in `-PexpectedCoreSha256`. Keep the stable JARs and POMs before cleaning for the candidate run. From Core, run `python3 -B tools/check-release.py` after the stable builds. For the candidate builds add `--candidate-commit` followed by the full Core revision. In a controller checkout at `68533823` or `b09e90fe`, run `python3 -B jenkins/artifacts/check_questweft_jars.py <directory>` on a directory containing one copy of each runtime JAR. Compare each digest against the ledger.

This check did not run CI, publish artifacts or exercise game clients. See [validation limits](validation.md) for gameplay evidence.
