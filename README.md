# Starter Mod

A minimal NeoForge Minecraft 1.21.1 mod project for Java 21.

## Project Layout

- `src/main/java` contains mod code.
- `src/main/resources/META-INF/neoforge.mods.toml` contains NeoForge mod metadata.
- `gradle.properties` controls Minecraft, NeoForge, and mod versions.

## Setup

1. Install JDK 21.
2. Install Gradle, or generate a Gradle wrapper after Gradle is available:

```powershell
gradle wrapper
```

3. Refresh/import the Gradle project in your IDE.
4. Run the client from your IDE's generated Gradle tasks, or use:

```powershell
.\gradlew runClient
```

## Build

```powershell
.\gradlew build
```

The built mod jar will be written to `build/libs`.
