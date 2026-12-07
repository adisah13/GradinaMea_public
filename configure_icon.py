from pathlib import Path
import re
manifest = Path("app/src/main/AndroidManifest.xml")
if not manifest.exists():
    raise SystemExit("Nu găsesc app/src/main/AndroidManifest.xml. Rulează scriptul din rădăcina proiectului.")
text = manifest.read_text(encoding="utf-8")
match = re.search(r"<application\b[^>]*>", text, flags=re.S)
if not match:
    raise SystemExit("Nu am găsit eticheta <application>. Manifestul nu a fost modificat.")
tag = match.group(0)
if "android:icon=" in tag or "android:roundIcon=" in tag:
    raise SystemExit("Manifestul conține deja android:icon sau android:roundIcon. Nu modific nimic automat.")
backup = manifest.with_name("AndroidManifest.xml.backup-blueglass-icon")
backup.write_text(text, encoding="utf-8")
new_tag = tag[:-1] + '\n        android:icon="@mipmap/ic_launcher"\n        android:roundIcon="@mipmap/ic_launcher_round">'
manifest.write_text(text[:match.start()] + new_tag + text[match.end():], encoding="utf-8")
print("OK: pictograma a fost configurată în AndroidManifest.xml")
print(f"Backup creat: {backup.name}")
