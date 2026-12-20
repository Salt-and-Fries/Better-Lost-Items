import java.util.zip.ZipFile

plugins {
    base
    id("dev.prism")
}

group = "org.saltslostitems"
version = "1.3.1"

prism {
    metadata {
        modId = "salts_lost_items"
        name = "Salt's Lost Items"
        description = "Tracks despawned and death-lost items, then lets players recover them through wandering traders."
        license = "All-Rights-Reserved"
    }

    version("26.1.2") {
        neoFormVersion = "26.1.2-1"
        fabric {
            loaderVersion = "0.19.2"
            fabricApi("0.149.0+26.1.2")
        }
        neoforge {
            loaderVersion = "26.1.2.59-beta"
        }
    }

    version("1.21.11") {
        neoFormVersion = "1.21.11-20251209.172050"
        fabric {
            loaderVersion = "0.19.2"
            fabricApi("0.141.4+1.21.11")
        }
        neoforge {
            loaderVersion = "21.11.42"
        }
    }

    version("1.21.1") {
        neoFormVersion = "1.21.1-20240808.144430"
        fabric {
            loaderVersion = "0.16.10"
            fabricApi("0.116.1+1.21.1")
        }
        neoforge {
            loaderVersion = "21.1.95"
        }
    }

    version("1.20.1") {
        fabric {
            loaderVersion = "0.16.10"
            fabricApi("0.92.6+1.20.1")
        }
        forge {
            loaderVersion = "47.4.0"
            mixins {
                config("salts_lost_items.mixins.json")
                refmap("salts_lost_items.refmap.json")
            }
        }
    }
}

// Each game API family is compiled against the target's own Minecraft classes.
// Prism wires src/main/java and the version-specific common sources into both loaders.
subprojects {
    if (path.count { it == ':' } == 2) {
        val minecraft = parent!!.name
        val family = if (minecraft in setOf("1.20.1", "1.21.1")) "classic" else "modern"
        val loader = name
        plugins.withId("java") {
            extensions.getByType<SourceSetContainer>().named("main") {
                if (loader == "common") {
                    java.srcDir(rootProject.file("versions/common/src/minecraft/java"))
                    java.srcDir(rootProject.file("versions/common/src/$family/java"))
                    if (minecraft != "1.20.1") {
                        java.srcDir(rootProject.file("versions/common/src/components/java"))
                    }
                } else if (loader == "fabric" || loader == "neoforge") {
                    java.srcDir(rootProject.file("versions/common/src/$loader/java"))
                }
            }
            if (minecraft == "1.20.1" && loader == "fabric") {
                // Forge consumes a refmap. Loom remaps Fabric injections directly.
                tasks.named<ProcessResources>("processResources") {
                    filesMatching("salts_lost_items.mixins.json") {
                        filter { line -> if (line.contains("\"refmap\"")) null else line }
                    }
                }
            }
            tasks.named<Jar>("jar") {
                from(rootProject.file("LICENSE.txt"))
            }
        }
    }
}

// Collect only the distributable, remapped loader JARs. Common and source JARs stay in their modules.
val loaders = subprojects.filter { it.name in setOf("fabric", "forge", "neoforge") }
val collectMods = tasks.register<Sync>("collectMods") {
    group = "build"
    description = "Collect the installable builds from every configured loader."
    into(layout.buildDirectory.dir("mods"))
    for (loader in loaders) {
        dependsOn("${loader.path}:assemble")
        from(loader.layout.buildDirectory.dir("libs")) {
            include("salts_lost_items-*-${rootProject.version}.jar")
        }
    }
}

tasks.assemble {
    dependsOn(collectMods)
}

// Check the actual release archives after Loom and Forge have remapped them.
val expectedMods = loaders.associate { loader ->
    val (platform, metadata) = when (loader.name) {
        "fabric" -> "Fabric" to "fabric.mod.json"
        "forge" -> "Forge" to "META-INF/mods.toml"
        else -> "NeoForge" to "META-INF/neoforge.mods.toml"
    }
    val name = "salts_lost_items-${loader.parent!!.name}-$platform-$version.jar"
    name to metadata
}

val verifyModJars = tasks.register("verifyModJars") {
    group = "verification"
    description = "Check that every loader JAR contains the mod, UI, metadata and mixins."
    dependsOn(collectMods)
    val mods = layout.buildDirectory.dir("mods")
    inputs.dir(mods)
    doLast {
        val jars = mods.get().asFile.listFiles().orEmpty().associateBy { it.name }
        check(jars.keys == expectedMods.keys) {
            "Expected ${expectedMods.keys}, found ${jars.keys}"
        }
        for ((name, metadata) in expectedMods) {
            ZipFile(jars.getValue(name)).use { jar ->
                val base = "org/saltslostitems"
                val entries = listOf(
                    metadata,
                    "salts_lost_items.mixins.json",
                    "assets/salts_lost_items/textures/gui/lost_items_recovery.png",
                    "$base/LostItemsStorage.class",
                    "$base/CaptureJournal.class",
                    "$base/MarketMenu.class",
                    "$base/RecoveryRulesPayload.class",
                    "$base/mixin/ItemLifecycleMixin.class",
                    "$base/mixin/ItemRemovalMixin.class",
                    "$base/client/LostItemsRecoveryMenuScreen.class",
                    "$base/mixin/ItemEntityMixin.class"
                )
                for (entry in entries) {
                    check(jar.getEntry(entry) != null) { "$name is missing $entry" }
                }
                val fixtures = listOf("ServerChecks", "MarketChecks", "StorageChecks", "FetchChecks", "ContainerChecks", "TestInput")
                for (fixture in fixtures) {
                    check(jar.getEntry("$base/$fixture.class") == null) { "$name contains test class $fixture" }
                }
                if (metadata == "META-INF/mods.toml") {
                    check(jar.getEntry("salts_lost_items.refmap.json") != null) { "$name is missing its Forge refmap" }
                }
            }
        }
    }
}

tasks.check {
    dependsOn(verifyModJars)
}
