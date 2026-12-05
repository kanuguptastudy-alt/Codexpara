from pathlib import Path
import re
import shutil
import sys

root = Path(sys.argv[1]).resolve()
overlay = Path(__file__).resolve().parent
package_dir = root / "app/src/main/java/crescentric/freeprint/otg"
ui_dir = package_dir / "ui"

def replace_required(path: Path, old: str, new: str):
    text = path.read_text(encoding="utf-8")
    if old not in text:
        raise SystemExit(f"Expected patch anchor not found in {path}: {old[:100]!r}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

# Keep the upstream USB/IP-over-USB/eSCL engine and all of its native sources intact.
shutil.copy2(overlay / "StudioScreen.kt", ui_dir / "StudioScreen.kt")

main = package_dir / "MainActivity.kt"
replace_required(
    main,
    "import crescentric.freeprint.otg.ui.HomeScreen",
    "import crescentric.freeprint.otg.ui.HomeScreen\nimport crescentric.freeprint.otg.ui.StudioScreen",
)
replace_required(main, "private enum class Screen { HOME, ABOUT }", "private enum class Screen { HOME, ABOUT, STUDIO }")
replace_required(
    main,
    "Screen.HOME -> HomeScreen(vm, scanVm, onOpenAbout = { screen = Screen.ABOUT })",
    "Screen.HOME -> HomeScreen(vm, scanVm, onOpenAbout = { screen = Screen.ABOUT }, onOpenStudio = { screen = Screen.STUDIO })",
)
replace_required(
    main,
    "Screen.ABOUT -> {\n                            BackHandler { screen = Screen.HOME }\n                            AboutScreen(vm, onBack = { screen = Screen.HOME })\n                        }",
    "Screen.ABOUT -> {\n                            BackHandler { screen = Screen.HOME }\n                            AboutScreen(vm, onBack = { screen = Screen.HOME })\n                        }\n                        Screen.STUDIO -> {\n                            BackHandler { screen = Screen.HOME }\n                            StudioScreen(onBack = { screen = Screen.HOME })\n                        }",
)

home = ui_dir / "HomeScreen.kt"
replace_required(
    home,
    "import androidx.compose.material.icons.filled.Info",
    "import androidx.compose.material.icons.filled.Edit\nimport androidx.compose.material.icons.filled.Info",
)
replace_required(
    home,
    "fun HomeScreen(vm: PrintViewModel, scanVm: ScanViewModel, onOpenAbout: () -> Unit)",
    "fun HomeScreen(vm: PrintViewModel, scanVm: ScanViewModel, onOpenAbout: () -> Unit, onOpenStudio: () -> Unit)",
)
replace_required(
    home,
    "                    IconButton(onClick = onOpenAbout) {",
    "                    IconButton(onClick = onOpenStudio) {\n                        Icon(Icons.Default.Edit, contentDescription = \"Open PDF and image tools\")\n                    }\n                    IconButton(onClick = onOpenAbout) {",
)
replace_required(home, "Text(stringResource(R.string.app_name),", "Text(\"PrintStudio\",")

# Brand and package identity. The original namespace is retained so the inherited OTG code stays untouched.
gradle = root / "app/build.gradle.kts"
text = gradle.read_text(encoding="utf-8")
text = text.replace('applicationId = "crescentric.freeprint.otg"', 'applicationId = "com.kanu.printstudio"')
text = text.replace("versionCode = 10", "versionCode = 11")
text = text.replace('versionName = "2.1.0"', 'versionName = "1.0.0"')
gradle.write_text(text, encoding="utf-8")

settings = root / "settings.gradle.kts"
replace_required(settings, 'rootProject.name = "freeprint"', 'rootProject.name = "PrintStudio"')

manifest = root / "app/src/main/AndroidManifest.xml"
replace_required(manifest, 'android:label="@string/app_name"', 'android:label="PrintStudio"')

for strings_file in (root / "app/src/main/res").glob("values*/strings.xml"):
    text = strings_file.read_text(encoding="utf-8")
    text, count = re.subn(r'(<string name="app_name"[^>]*>).*?(</string>)', r'\1PrintStudio\2', text, count=1, flags=re.S)
    if count:
        strings_file.write_text(text, encoding="utf-8")

# Update the product changelog while retaining upstream history.
changelog = root / "CHANGELOG.md"
if changelog.exists():
    existing = changelog.read_text(encoding="utf-8")
    if "PrintStudio 1.0.0" not in existing:
        changelog.write_text(
            "# PrintStudio 1.0.0\n\n"
            "- Rebranded Android application built on the GPL-3.0 Free Print codebase.\n"
            "- Preserves the upstream USB OTG IPP printing and eSCL flatbed scanning implementation.\n"
            "- Adds a local PDF studio for combining PDF/image pages, reordering, rotating, removing and exporting pages.\n"
            "- Adds a local image editor for rotate, centre crop, grayscale and brightness adjustments.\n\n"
            + existing,
            encoding="utf-8",
        )

print(f"Applied PrintStudio overlay to {root}")
