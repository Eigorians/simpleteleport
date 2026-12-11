plugins {
    java
    id("xyz.jpenilla.run-paper") version "2.3.1"
}

group = "com.alpha6000"
version = "2.0"

repositories {
    mavenCentral()
    maven {
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
    // Dynmap の API（マーカー連携用）
    maven {
        url = uri("https://repo.mikeprimm.com/")
    }
    // Vault の API（ワープ演出の購入用）
    maven {
        url = uri("https://jitpack.io")
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    // Dynmap は任意。入っていれば共有地点をマーカーとして表示する
    compileOnly("us.dynmap:DynmapCoreAPI:3.7-beta-6")
    // Vault も任意。入っていればワープ演出をお金で買えるようにする
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") {
        isTransitive = false
    }
}

// Java 25 でコンパイル（Gradle 自体は IntelliJ の Gradle JVM = corretto-24 で動く）
val targetJavaVersion = 25
java {
    toolchain.languageVersion = JavaLanguageVersion.of(targetJavaVersion)
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release = targetJavaVersion
    }

    runServer {
        // 実行サーバーのバージョン。Paper のバージョンアップに合わせて変更してください
        minecraftVersion("26.3")
    }

    processResources {
        val props = mapOf("version" to version)
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") {
            expand(props)
        }
    }
}

// ビルドした jar をサーバーの plugins/update に置く。
// サーバーは次の起動時に plugins の jar をこれで置き換える（bukkit.yml の update-folder）ので、
// サーバーが動いていても安全にビルドできる。反映はサーバーの再起動時。
// update フォルダの jar は plugins にある同じファイル名の jar しか置き換えないので、
// バージョンが変わっても、サーバーに入っている jar と同じ名前でコピーする。
val serverPluginsDir = file("C:/Users/tanak/Minecraft/MC_Server/plugins")
tasks.register<Copy>("copyJar") {
    onlyIf { serverPluginsDir.exists() }
    from(tasks.jar.flatMap { it.archiveFile })
    into(serverPluginsDir.resolve("update"))
    val deployedName = serverPluginsDir.listFiles { file -> file.name.matches(Regex("simpleteleport.*\\.jar")) }
        ?.firstOrNull()?.name
    if (deployedName != null) {
        rename { deployedName }
    }
}

// build が成功したら自動で copyJar を実行
tasks.build {
    finalizedBy("copyJar")
}
