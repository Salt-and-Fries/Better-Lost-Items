import java.util.zip.ZipFile

plugins {
    base
    id("dev.prism")
}

group = "org.saltslostitems"
version = "1.4"

prism {
    metadata {
        modId = "salts_lost_items"
        name = "Salt's Lost Items"
        description = "Tracks despawned and death-lost items, then lets players recover them through wandering traders."
        license = "All-Rights-Reserved"
    }

    version("26.4") {
        neoFormVersion = "26.4-1"
        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.169.4+26.4")
        }
        neoforge {
            loaderVersion = "26.4.0.34-beta"
        }
    }

    version("26.3") {
        neoFormVersion = "26.3-2"
        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.166.2+26.3")
        }
        neoforge {
            loaderVersion = "26.3.0.119"
        }
    }

    version("26.2") {
        neoFormVersion = "26.2-2"
        fabric {
            loaderVersion = "0.20.1"
            fabricApi("0.161.0+26.2")
        }
        neoforge {
            loaderVersion = "26.2.0.93"
        }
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
        val drop = if (minecraft.startsWith("26.")) minecraft.split('.')[1].toInt() else 0
        plugins.withId("java") {
            extensions.getByType<SourceSetContainer>().named("main") {
                if (drop > 0) {
                    val source = if (loader == "common") "java" else loader
                    java.srcDir(rootProject.file("versions/common/src/26/$source"))
                }
                if (loader == "common") {
                    val registries = if (drop >= 2) "26_2" else "pre26_2"
                    java.srcDir(rootProject.file("versions/common/src/$registries/java"))
                    if (drop < 4) {
                        java.srcDir(rootProject.file("versions/common/src/pre26_4/java"))
                        if (drop > 0) java.srcDir(rootProject.file("versions/common/src/26/legacyGui"))
                    }
                    val inventory = if (drop >= 3) "26_3" else "pre26_3"
                    java.srcDir(rootProject.file("versions/common/src/$inventory/java"))
                    if (family == "modern" && drop < 3) {
                        java.srcDir(rootProject.file("versions/common/src/modern/glfw"))
                    }
                    java.srcDir(rootProject.file("versions/common/src/minecraft/java"))
                    java.srcDir(rootProject.file("versions/common/src/$family/java"))
                    if (minecraft != "1.20.1") {
                        java.srcDir(rootProject.file("versions/common/src/components/java"))
                    }
                } else if (loader == "fabric" || loader == "neoforge") {
                    java.srcDir(rootProject.file("versions/common/src/$loader/java"))
                    if (loader == "fabric" && drop < 4) {
                        java.srcDir(rootProject.file("versions/common/src/pre26_4/fabric"))
                    }
                    if (loader == "neoforge" && drop in 1..3) {
                        java.srcDir(rootProject.file("versions/common/src/26/legacyNeoForge"))
                    }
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
            if (minecraft == "26.4" && loader != "common") {
                val distribution = extensions.getByType<BasePluginExtension>().archivesName.map {
                    it.replace("-26.4-", "-26.4.x-")
                }
                tasks.withType<Jar>().configureEach { archiveBaseName.set(distribution) }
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
    val game = if (loader.parent!!.name == "26.4") "26.4.x" else loader.parent!!.name
    val name = "salts_lost_items-$game-$platform-$version.jar"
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
                    "$base/MarketHistory.class",
                    "$base/PriceBook.class",
                    "$base/ItemEconomy.class",
                    "$base/ItemTraitReader.class",
                    "$base/client/RecoveryCostFields.class",
                    "$base/RecoveryRulesPayload.class",
                    "$base/mixin/ItemLifecycleMixin.class",
                    "$base/mixin/ItemRemovalMixin.class",
                    "$base/client/LostItemsRecoveryMenuScreen.class",
                    "$base/mixin/ItemEntityMixin.class"
                )
                for (entry in entries) {
                    check(jar.getEntry(entry) != null) { "$name is missing $entry" }
                }
                val fixtures = listOf("ServerChecks", "EconomyChecks", "TraitChecks", "MarketChecks", "ModeChecks", "StorageChecks", "FetchChecks", "ContainerChecks", "TestInput")
                for (fixture in fixtures) {
                    check(jar.getEntry("$base/$fixture.class") == null) { "$name contains test class $fixture" }
                }
                val platform = name.substringBeforeLast('-').substringAfterLast('-')
                val entrypoint = jar.getEntry("$base/SaltsLostItems$platform.class")
                check(entrypoint != null) { "$name has no entry point for $platform" }
                val code = jar.getInputStream(entrypoint).use { it.readBytes().toString(Charsets.ISO_8859_1) }
                check("probe_alloy" !in code) { "$name registers the test item" }
                if ("-26.4.x-" in name) {
                    val manifest = jar.getInputStream(jar.getEntry(metadata)).bufferedReader().use { it.readText() }
                    val compact = manifest.filterNot { it.isWhitespace() }
                    if (metadata == "fabric.mod.json") {
                        check("\"minecraft\":[\"26.4\",\"26.4.1\"]" in compact) { "$name must support both 26.4 releases" }
                    } else {
                        check("versionRange=\"[26.4,26.4.1]\"" in compact) { "$name has the wrong Minecraft range" }
                        check("versionRange=\"[26.4.0.34-beta,)\"" in compact) { "$name must allow 26.4 NeoForge" }
                    }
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
