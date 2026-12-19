#!/usr/bin/env python3
"""Verify AuthGuard's built jars and vendored libraries."""

import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.search(
    r"^pluginVersion=(.+)$",
    (ROOT / "gradle.properties").read_text(encoding="utf-8"),
    re.MULTILINE,
).group(1).strip()

errors: list[str] = []


def check(condition: bool, message: str) -> None:
    if not condition:
        errors.append(message)


def jar(path: str) -> Path:
    return ROOT / path


def with_zip(path: str, action) -> None:
    file = jar(path)
    if not file.is_file():
        errors.append(f"missing jar: {path}")
        return
    try:
        with zipfile.ZipFile(file) as archive:
            bad = archive.testzip()
            check(bad is None, f"{path}: corrupt entry {bad}")
            action(archive)
    except (OSError, zipfile.BadZipFile) as exc:
        errors.append(f"{path}: cannot read jar ({exc})")


def text(archive: zipfile.ZipFile, name: str) -> str:
    return archive.read(name).decode("utf-8", errors="replace")


def require_entries(path: str, names: list[str]) -> None:
    def verify(archive: zipfile.ZipFile) -> None:
        present = set(archive.namelist())
        for name in names:
            check(name in present, f"{path}: missing {name}")

    with_zip(path, verify)


def require_absent(path: str, prefixes: list[str]) -> None:
    def verify(archive: zipfile.ZipFile) -> None:
        for name in archive.namelist():
            if any(name.startswith(prefix) for prefix in prefixes):
                errors.append(f"{path}: unexpected entry {name}")

    with_zip(path, verify)


def require_class21(path: str, names: list[str]) -> None:
    def verify(archive: zipfile.ZipFile) -> None:
        for name in names:
            try:
                data = archive.read(name)
            except KeyError:
                errors.append(f"{path}: missing class {name}")
                continue
            check(data[:4] == b"\xca\xfe\xba\xbe", f"{path}: {name} is not a class file")
            if len(data) >= 8:
                major = int.from_bytes(data[6:8], "big")
                check(major == 65, f"{path}: {name} is class version {major}, expected 65")

    with_zip(path, verify)


def verify_all_jars_are_valid() -> None:
    jars = sorted(
        p for p in ROOT.rglob("*.jar")
        if ".gradle" not in p.parts and "build/tmp" not in p.parts
    )
    check(bool(jars), "no jars found")
    for path in jars:
        try:
            with zipfile.ZipFile(path) as archive:
                bad = archive.testzip()
                check(bad is None, f"{path.relative_to(ROOT)}: corrupt entry {bad}")
        except (OSError, zipfile.BadZipFile) as exc:
            errors.append(f"{path.relative_to(ROOT)}: cannot read jar ({exc})")


def verify_server_jar() -> None:
    path = f"build/libs/AuthGuard-{VERSION}.jar"
    required = [
        "plugin.yml", "config.yml", "messages.yml", "storage.yml",
        "org/Fluxoah/gatekeeper/Gatekeeper.class",
        "org/Fluxoah/gatekeeper/auth/AuthManager.class",
        "org/Fluxoah/gatekeeper/api/AuthGuardAPI.class",
        "org/bouncycastle/jce/provider/BouncyCastleProvider.class",
        "org/sqlite/JDBC.class",
        "kotlin/Unit.class",
    ]
    require_entries(path, required)
    require_class21(path, [
        "org/Fluxoah/gatekeeper/Gatekeeper.class",
        "org/Fluxoah/gatekeeper/auth/AuthManager.class",
    ])
    require_absent(path, ["com/velocitypowered/"])

    def verify(archive: zipfile.ZipFile) -> None:
        descriptor = text(archive, "plugin.yml")
        for line in [
            f"version: {VERSION}",
            'api-version: "1.21"',
            "main: org.Fluxoah.gatekeeper.Gatekeeper",
            "folia-supported: true",
        ]:
            check(line in descriptor, f"{path}: plugin.yml missing {line}")
        check("${" not in descriptor, f"{path}: plugin.yml has unexpanded placeholders")

        config = text(archive, "config.yml")
        for key in [
            "expiry-seconds: 600",
            "cleanup-seconds: 60",
            "timeout-check-ticks: 20",
            "color: BLUE",
            "style: SOLID",
            "join-message-delay-ticks: 2",
            "post-auth-teleport-delay-ticks: 2",
            "post-auth-settle-ticks: 5",
            "auth-spawn-delay-ticks: 2",
            "auth-spawn-retry-ticks: 2",
            "auth-spawn-settle-ticks: 20",
        ]:
            check(key in config, f"{path}: config.yml missing {key}")
        check(config.count("cleanup-seconds: 60") == 2,
              f"{path}: config.yml must configure both session and bot cleanup")

        messages = text(archive, "messages.yml")
        check("messages-version: 6" in messages, f"{path}: messages.yml version is stale")

        storage = text(archive, "storage.yml")
        check("type: sqlite" in storage, f"{path}: storage.yml is missing SQLite backend")

        manifest = text(archive, "META-INF/MANIFEST.MF")
        check(f"Implementation-Version: {VERSION}" in manifest,
              f"{path}: manifest version mismatch")

    with_zip(path, verify)


def verify_velocity_jar() -> None:
    path = f"build/libs/AuthGuard-Velocity-{VERSION}.jar"
    require_entries(path, [
        "velocity-plugin.json",
        "org/Fluxoah/gatekeeper/velocity/AuthGuardVelocityPlugin.class",
        "org/Fluxoah/gatekeeper/velocity/VelocityListener.class",
        "org/Fluxoah/gatekeeper/api/velocity/VelocityAuthGuardAPI.class",
        "org/Fluxoah/gatekeeper/protocol/AuthGuardProtocol.class",
        "kotlin/Unit.class",
    ])
    require_class21(path, ["org/Fluxoah/gatekeeper/velocity/AuthGuardVelocityPlugin.class"])
    require_absent(path, [
        "org/bukkit/", "io/papermc/paper/", "dev/folia/",
        "org/Fluxoah/gatekeeper/auth/", "org/Fluxoah/gatekeeper/db/",
        "org/Fluxoah/gatekeeper/config/", "org/Fluxoah/gatekeeper/messages/",
        "org/Fluxoah/gatekeeper/permissions/", "org/Fluxoah/gatekeeper/restrictions/",
        "org/Fluxoah/gatekeeper/spawn/", "org/Fluxoah/gatekeeper/integration/",
        "org/bouncycastle/", "org/sqlite/",
    ])

    def verify(archive: zipfile.ZipFile) -> None:
        descriptor = json.loads(text(archive, "velocity-plugin.json"))
        check(descriptor.get("version") == VERSION, f"{path}: descriptor version mismatch")
        check(descriptor.get("main") == "org.Fluxoah.gatekeeper.velocity.AuthGuardVelocityPlugin",
              f"{path}: descriptor main class mismatch")
        check("${" not in text(archive, "velocity-plugin.json"),
              f"{path}: descriptor has unexpanded placeholders")
        manifest = text(archive, "META-INF/MANIFEST.MF")
        check(f"Implementation-Version: {VERSION}" in manifest,
              f"{path}: manifest version mismatch")

    with_zip(path, verify)


def verify_module_and_library_jars() -> None:
    require_entries(f"common/build/libs/common-{VERSION}.jar", [
        "org/Fluxoah/gatekeeper/protocol/AuthGuardProtocol.class",
        "org/Fluxoah/gatekeeper/auth/PasswordHasher.class",
    ])
    require_entries(f"paper/build/libs/paper-{VERSION}.jar", [
        "org/Fluxoah/gatekeeper/Gatekeeper.class",
    ])
    require_entries(f"velocity/build/libs/velocity-{VERSION}.jar", [
        "org/Fluxoah/gatekeeper/velocity/AuthGuardVelocityPlugin.class",
    ])
    require_entries(f"api/paper/build/libs/AuthGuard-Paper-API-{VERSION}.jar", [
        "org/Fluxoah/gatekeeper/api/AuthGuardAPI.class",
        "org/Fluxoah/gatekeeper/api/event/AuthGuardAuthenticatedEvent.class",
    ])
    require_entries(f"api/velocity/build/libs/AuthGuard-Velocity-API-{VERSION}.jar", [
        "org/Fluxoah/gatekeeper/api/velocity/VelocityAuthGuardAPI.class",
    ])
    require_entries("build-logic/build/libs/authguard-build-logic.jar", [
        "META-INF/gradle-plugins/authguard.kotlin-common.properties",
        "authguard/KotlinCommonConventionPlugin.class",
    ])
    require_entries("libs/bcprov-jdk18on-1.81.jar", [
        "org/bouncycastle/jce/provider/BouncyCastleProvider.class",
    ])
    require_entries("libs/sqlite-jdbc-3.49.1.0.jar", ["org/sqlite/JDBC.class"])
    require_entries("libs/velocity-api-4.3.2.jar", [
        "com/velocitypowered/api/plugin/Plugin.class",
    ])

    def verify_wrapper(archive: zipfile.ZipFile) -> None:
        manifest = text(archive, "META-INF/MANIFEST.MF")
        check("Main-Class: org.gradle.wrapper.GradleWrapperMain" in manifest,
              "gradle-wrapper.jar: missing wrapper main class")

    with_zip("gradle/wrapper/gradle-wrapper.jar", verify_wrapper)


def main() -> int:
    verify_all_jars_are_valid()
    verify_server_jar()
    verify_velocity_jar()
    verify_module_and_library_jars()

    if errors:
        print("JAR verification FAILED:")
        for error in errors:
            print(f"  - {error}")
        return 1

    print("JAR verification passed: archives, descriptors, classes, resources and shading are valid.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
