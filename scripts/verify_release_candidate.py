#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.12"
# dependencies = []
# ///

# ─── How to run ───
# 1. Install uv (if not installed):
#      curl -LsSf https://astral.sh/uv/install.sh | sh
# 2. Run directly (no venv, no pip install needed):
#      uv run scripts/verify_release_candidate.py
# 3. Or make executable and run:
#      chmod +x scripts/verify_release_candidate.py && ./scripts/verify_release_candidate.py
# ──────────────────

from __future__ import annotations

import re
import xml.etree.ElementTree as ElementTree
from dataclasses import dataclass
from pathlib import Path
from typing import Final


ROOT: Final = Path(__file__).resolve().parent.parent
ANDROID_NAMESPACE: Final = "{http://schemas.android.com/apk/res/android}"

GRADLE_8_13_SHA256: Final = (
    "20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78"
)


@dataclass(frozen=True, slots=True)
class ContractViolationError(Exception):
    """Report one release-candidate contract that is not satisfied."""

    contract: str

    def __str__(self) -> str:
        return self.contract


def read(relative_path: str) -> str:
    return (ROOT / relative_path).read_text(encoding="utf-8")


def require(condition: bool, contract: str) -> None:
    if not condition:
        raise ContractViolationError(contract)


def require_pattern(pattern: str, contents: str, contract: str) -> None:
    require(re.search(pattern, contents, flags=re.MULTILINE) is not None, contract)


def verify_build_contract() -> None:
    root_build = read("build.gradle")
    app_build = read("app/build.gradle")
    gradle_properties = read("gradle.properties")
    require_pattern(
        r"com\.android\.tools\.build:gradle:8\.11\.\d+",
        root_build,
        "AGP must use a stable 8.11.x release",
    )
    require_pattern(
        r"org\.jetbrains\.kotlin:kotlin-gradle-plugin:2\.1\.20",
        root_build,
        "Kotlin must match AGP 8.11 data binding metadata",
    )
    require_pattern(
        r"com\.google\.devtools\.ksp:symbol-processing-gradle-plugin:2\.1\.20-1\.0\.32",
        root_build,
        "KSP must match Kotlin 2.1.20",
    )
    require_pattern(
        r"com\.google\.dagger:hilt-android-gradle-plugin:2\.55",
        root_build,
        "Hilt plugin must support Kotlin 2.1 metadata",
    )
    require_pattern(r"^\s*id 'com\.google\.devtools\.ksp'$", app_build, "KSP plugin must be enabled")
    require_pattern(r'def hilt_version = "2\.55"', app_build, "Hilt runtime/compiler versions must align")
    require_pattern(r'def moshi_version = "1\.15\.2"', app_build, "Moshi must use the latest stable 1.x")
    require_pattern(
        r'ksp "com\.squareup\.moshi:moshi-kotlin-codegen:\$moshi_version"',
        app_build,
        "Moshi codegen must use KSP",
    )
    require(
        re.search(r'kapt "com\.squareup\.moshi:moshi-kotlin-codegen:', app_build) is None,
        "Deprecated Moshi KAPT codegen must be removed",
    )
    require_pattern(r"^\s*compileSdk 36$", app_build, "compileSdk must be 36")
    require_pattern(r"^\s*targetSdk 36$", app_build, "targetSdk must be 36")
    require_pattern(r"^\s*buildConfig = true$", app_build, "BuildConfig generation must be module-scoped")
    require(
        "android.defaults.buildfeatures.buildconfig" not in gradle_properties,
        "remove the deprecated global BuildConfig feature flag",
    )
    require(
        "moshi-1.13.0.jar" not in gradle_properties,
        "remove the obsolete Moshi 1.13 Jetifier ignorelist",
    )
    require_pattern(
        r"^ksp\.incremental=false$",
        gradle_properties,
        "disable KSP incremental snapshots for the Kotlin 2.1/KSP 1 compatibility path",
    )
    require_pattern(r"^\s*minSdk 23$", app_build, "minSdk must remain 23")
    require_pattern(
        r'^\s*applicationId "com\.david0926\.foodinfo"$',
        app_build,
        "applicationId must remain unchanged",
    )
    require_pattern(
        r'versionCode \(System\.getenv\("BUILD_NUMBER"\) as Integer \?: 10020\)',
        app_build,
        "versionCode must preserve BUILD_NUMBER with fallback 10020",
    )
    require_pattern(
        r"androidTestImplementation 'androidx\.test:core:1\.7\.0'",
        app_build,
        "ActivityScenario must use the API 36-compatible AndroidX Test core",
    )
    require_pattern(
        r"androidTestImplementation 'androidx\.test\.ext:junit:1\.3\.0'",
        app_build,
        "AndroidX Test JUnit must match the stable 1.7 generation",
    )
    require_pattern(
        r"androidTestImplementation 'androidx\.test:runner:1\.7\.0'",
        app_build,
        "AndroidX Test runner must match the stable 1.7 generation",
    )
    require_pattern(
        r"androidTestImplementation 'androidx\.test\.espresso:espresso-core:3\.7\.0'",
        app_build,
        "Espresso must match the stable 1.7 generation",
    )
    require_pattern(
        r"disable 'NotificationPermission'",
        app_build,
        "suppress only Glide's unused NotificationTarget lint false positive",
    )


def verify_wrapper_contract() -> None:
    wrapper = read("gradle/wrapper/gradle-wrapper.properties")
    require(
        "gradle-8.13-bin.zip" in wrapper,
        "the wrapper distribution must be Gradle 8.13",
    )
    require(
        f"distributionSha256Sum={GRADLE_8_13_SHA256}" in wrapper,
        "the Gradle 8.13 wrapper checksum must match the official distribution",
    )


def verify_manifest_contract() -> None:
    manifest = ElementTree.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
    permissions = {
        element.attrib.get(f"{ANDROID_NAMESPACE}name")
        for element in manifest.findall("./uses-permission")
    }
    require(
        "android.permission.POST_NOTIFICATIONS" not in permissions,
        "do not request notification permission when the app has no notification behavior",
    )

    activities = manifest.findall("./application/activity")
    require(len(activities) == 3, "the manifest must continue to declare three activities")
    require(
        all(
            f"{ANDROID_NAMESPACE}screenOrientation" not in activity.attrib
            for activity in activities
        ),
        "all fixed activity orientation declarations must be removed",
    )
    application = manifest.find("./application")
    require(application is not None, "the application manifest node must exist")
    require(
        "LockedOrientationActivity" not in application.attrib.values(),
        "the obsolete locked-orientation lint suppression must be removed",
    )


def verify_landscape_onboarding_contract() -> None:
    landscape = ROOT / "app/src/main/res/layout-land/fragment_onboard.xml"
    require(
        landscape.is_file(),
        "onboarding must provide a landscape-specific layout resource",
    )
    layout = ElementTree.parse(landscape).getroot()
    require(
        layout.find(".//ScrollView") is not None,
        "landscape onboarding text must have a scroll fallback",
    )
def verify_release_metadata_contract() -> None:
    require(
        read("version.properties").strip() == "versionName=1.2.3",
        "versionName must be 1.2.3",
    )
    changelog = ROOT / "fastlane/metadata/android/ko-KR/changelogs/1.2.3.txt"
    require(changelog.is_file(), "the Korean 1.2.3 changelog must exist")
    require(changelog.read_text(encoding="utf-8").strip() != "", "the changelog must not be empty")


def verify_workflow_contract() -> None:
    deploy = read(".github/workflows/fastlaneDeploy.yml")
    fastfile = read("fastlane/Fastfile")
    app_build = read("app/build.gradle")
    gitignore = read(".gitignore")
    for option in (
        "skip_upload_metadata: true",
        "skip_upload_images: true",
        "skip_upload_screenshots: true",
        "skip_upload_changelogs: false",
    ):
        require(
            fastfile.count(option) == 2,
            f"internal and production Play uploads must set {option}",
        )
    java_setup = deploy.index("actions/setup-java@v4")
    ruby_setup = deploy.index("ruby/setup-ruby@v1")
    require(java_setup < ruby_setup, "Java must be configured before Ruby and Gradle deployment")
    require_pattern(r"^\s+java-version: '17'$", deploy, "manual deployment must use Java 17")
    require_pattern(r"^\s+distribution: 'temurin'$", deploy, "manual deployment must use Temurin")
    require_pattern(r"^\s+cache: gradle$", deploy, "manual deployment must enable the Gradle cache")
    require(
        'echo "BUILD_NUMBER=$(($GITHUB_RUN_NUMBER+10000))" >> $GITHUB_ENV' in deploy,
        "manual deployment must preserve BUILD_NUMBER override semantics",
    )
    require(not (ROOT / "key.jks").exists(), "private upload keystore must not be stored in the repository")
    require_pattern(r"(?m)^\*\.jks$", gitignore, "all JKS keystores must be ignored")
    require_pattern(r"(?m)^\*\.keystore$", gitignore, "all Android keystores must be ignored")
    require_pattern(r"(?m)^/\.signing/$", gitignore, "runner signing material must be ignored")
    for secret_name in (
        "UPLOAD_KEYSTORE_BASE64",
        "UPLOAD_STORE_PASSWORD",
        "UPLOAD_KEY_ALIAS",
        "UPLOAD_KEY_PASSWORD",
    ):
        require(
            f"secrets.{secret_name}" in deploy,
            f"manual deployment must use the {secret_name} GitHub secret",
        )
    require_pattern(
        r'printf \'%s\' "\$UPLOAD_KEYSTORE_BASE64" \| base64 --decode > \.signing/upload-key\.jks',
        deploy,
        "manual deployment must restore the upload keystore only at runner time",
    )
    require(
        "secrets.STORE_PASSWORD" not in deploy
        and "secrets.KEY_ALIAS" not in deploy
        and "secrets.KEY_PASSWORD" not in deploy,
        "manual deployment must not use the legacy upload-key secret namespace",
    )
    require(
        'rootProject.file(".signing/upload-key.jks")' in app_build and '../key.jks' not in app_build,
        "release signing must use the ignored runner-time keystore path",
    )
    require(
        not (ROOT / ".github/workflows/androidRelease.yml").exists(),
        "the obsolete release-branch workflow must be removed",
    )
    workflow_paths = tuple((ROOT / ".github/workflows").glob("*.yml")) + tuple(
        (ROOT / ".github/workflows").glob("*.yaml")
    )
    workflow_contents = "\n".join(path.read_text(encoding="utf-8") for path in workflow_paths)
    require(
        all(
            f"secrets.{legacy_name}" not in workflow_contents
            for legacy_name in ("STORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
        ),
        "workflows must not reference the legacy upload-key secret namespace",
    )


def verify_ci_contract() -> None:
    workflow = read(".github/workflows/android.yml")
    require_pattern(
        r"(?m)^\s*pull_request:\s*$",
        workflow,
        "Android CI must gate pull requests",
    )
    require_pattern(
        r"python3 scripts/verify_release_candidate\.py",
        workflow,
        "Android CI must run the release source contracts",
    )
    for task in (
        ":app:testDebugUnitTest",
        ":app:lintDebug",
        ":app:bundleDebug",
        ":app:assembleDebugAndroidTest",
    ):
        require(task in workflow, f"Android CI must execute {task}")


def main() -> None:
    verify_build_contract()
    verify_wrapper_contract()
    verify_manifest_contract()
    verify_landscape_onboarding_contract()
    verify_release_metadata_contract()
    verify_workflow_contract()
    verify_ci_contract()
    print("PASS: Android 16 release-candidate source contracts")


if __name__ == "__main__":
    main()
