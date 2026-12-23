import xyz.jpenilla.resourcefactory.bukkit.BukkitPluginYaml
import xyz.jpenilla.resourcefactory.bukkit.Permission
import xyz.jpenilla.resourcefactory.paper.PaperPluginYaml

plugins {
    id("java")
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
    id("xyz.jpenilla.resource-factory-paper-convention") version "1.4.0"
}

group = "dev.lyphium"
version = "1.6.3"
description = "Simple Easter egg hunt plugin"

repositories {
    mavenCentral()
    maven {
        name = "papi-repo"
        url = uri("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    }
}

dependencies {
    paperweight.paperDevBundle("26.3.build.+")
    compileOnly("me.clip:placeholderapi:2.12.3")

    compileOnly("org.projectlombok:lombok:1.18.48")
    annotationProcessor("org.projectlombok:lombok:1.18.48")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    compileJava {
        options.release = 25
    }
}

paperPluginYaml {
    main = "dev.lyphium.egghunt.EggHunt"
    load = BukkitPluginYaml.PluginLoadOrder.POSTWORLD
    apiVersion = "26.3"
    author = "Lyphion"
    website = "https://github.com/Lyphion/EggHunt"
    dependencies.server.register("PlaceholderAPI") {
        load = PaperPluginYaml.Load.BEFORE
        required = false
    }
    permissions {
        register("egghunt.admin") {
            description = "Admin permission"
            default = Permission.Default.OP
            children("egghunt.configure", "egghunt.find", "egghunt.leaderboard", "egghunt.spawn", "egghunt.toggle")
        }
        register("egghunt.configure") {
            description = "Permission to configure eggs and drops"
            default = Permission.Default.OP
        }
        register("egghunt.find") {
            description = "Permission to easily find eggs"
            default = Permission.Default.OP
        }
        register("egghunt.leaderboard") {
            description = "Permission to view leaderboard"
            default = Permission.Default.NOT_OP
        }
        register("egghunt.spawn") {
            description = "Permission to spawn eggs"
            default = Permission.Default.OP
        }
        register("egghunt.toggle") {
            description = "Permission to toggle the spawning of eggs"
            default = Permission.Default.OP
        }
    }
}

