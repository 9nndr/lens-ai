#!/usr/bin/env python3
"""Drive Lens AI on a booted emulator: open a photo, apply Snapseed Natural, compare, save.

Fatal (fails the job): the app does not launch, the editor never shows a photo, the preset
cannot be applied, the save produces no gallery file, or a FATAL EXCEPTION / ANR appears.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.lensai.app"
ACT = f"{PKG}/.MainActivity"
OUT = "screenshots"
os.makedirs(OUT, exist_ok=True)

results = {"steps": {}, "fatal": [], "warnings": []}


def run(cmd, check=False):
    r = subprocess.run(cmd, capture_output=True, text=True)
    if check and r.returncode != 0:
        raise SystemExit(f"command failed: {' '.join(cmd)}\n{r.stdout}\n{r.stderr}")
    return r.stdout + r.stderr


def adb(*args, check=False):
    return run(["adb", *args], check=check)


def shot(name):
    adb("shell", "screencap", "-p", "/sdcard/shot.png")
    adb("pull", "/sdcard/shot.png", f"{OUT}/{name}")
    print("shot", name)


def ui_nodes():
    for _ in range(6):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        xml = adb("shell", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in xml:
            try:
                root = ET.fromstring(xml)
            except ET.ParseError:
                time.sleep(1)
                continue
            nodes = []
            for n in root.iter("node"):
                m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.get("bounds") or "")
                if not m:
                    continue
                x1, y1, x2, y2 = (int(v) for v in m.groups())
                nodes.append({
                    "text": n.get("text") or "",
                    "desc": n.get("content-desc") or "",
                    "x": (x1 + x2) // 2,
                    "y": (y1 + y2) // 2,
                    "w": x2 - x1,
                    "h": y2 - y1,
                })
            return nodes
        time.sleep(1)
    return []


def find(nodes, *needles):
    for needle in needles:
        hits = [n for n in nodes
                if (needle.lower() in n["text"].lower() or needle.lower() in n["desc"].lower())
                and n.get("w", 0) > 10 and n.get("h", 0) > 10]
        if hits:
            return max(hits, key=lambda n: n["w"] * n["h"])
    return None


def find_exact(nodes, *labels):
    """A chip whose text is exactly one of these, so "AI Enhance + Snapseed Natural" is never
    mistaken for the "Snapseed Natural" preset."""
    for label in labels:
        for n in nodes:
            text = (n["text"] or "").strip()
            if text == label and n.get("w", 0) > 10 and n.get("h", 0) > 10:
                return n
    return None


def tap(node, label):
    print("tap", label, "at", node["x"], node["y"])
    adb("shell", "input", "tap", str(node["x"]), str(node["y"]))
    time.sleep(2)


def fatal(reason):
    results["fatal"].append(reason)
    print("FATAL:", reason)


def finish():
    if results["fatal"]:
        print("steps:", results["steps"])
        sys.exit(1)


def main():
    adb("logcat", "-c")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", ACT, "--ez", "open_sample", "true", check=True)
    time.sleep(6)
    shot("01_editor.png")

    nodes = ui_nodes()
    results["steps"]["app_launched"] = bool(nodes)
    if not nodes:
        fatal("no UI nodes after launch")
        finish()

    # the editor must have loaded the bundled sample: the title row shows its pixel size
    size_node = find(nodes, "×")
    results["steps"]["photo_loaded"] = size_node is not None
    if size_node is None:
        fatal("the sample photo never reached the editor")

    opened_failed = find(nodes, "تعذّر فتح هذه الصورة", "Could not open this photo")
    if opened_failed is not None:
        fatal("the app reported it could not open the photo: " + opened_failed["text"])

    presets = find(nodes, "Presets", "وصفات جاهزة")
    if presets is None:
        fatal("the presets chip is missing in the editor")
        finish()
    tap(presets, "presets chip")
    shot("02_presets.png")

    snapseed = find_exact(ui_nodes(), "Snapseed Natural") or find_exact(ui_nodes(), "سنابسيد الطبيعي")
    if snapseed is None:
        fatal("the Snapseed Natural preset is missing")
        finish()
    tap(snapseed, "snapseed natural")
    time.sleep(4)
    shot("03_snapseed_applied.png")
    results["steps"]["preset_applied"] = True

    compare = find(ui_nodes(), "Compare", "مقارنة")
    if compare is not None:
        tap(compare, "compare")
        shot("04_compare.png")
        adb("shell", "input", "swipe", "540", "900", "300", "900", "300")
        time.sleep(1)
        shot("05_compare_dragged.png")
        results["steps"]["compare"] = True
    else:
        results["warnings"].append("compare button not found")

    save = find(ui_nodes(), "Save", "حفظ")
    if save is None:
        fatal("the save button is missing")
        finish()
    tap(save, "save")
    time.sleep(2)
    shot("06_saved.png")
    time.sleep(4)
    shot("07_after_save.png")

    listing = adb("shell", "ls -1 '/sdcard/Pictures/Lens AI'")
    results["steps"]["gallery_files"] = listing.strip().splitlines()
    if not listing.strip() or "No such file" in listing:
        fatal("nothing was written to the gallery")
    else:
        print("gallery:", listing.strip())

    log = adb("logcat", "-d")
    for marker in ("FATAL EXCEPTION", "ANR in com.lensai.app"):
        if marker in log:
            fatal(f"{marker} in logcat")
            for line in log.splitlines():
                if marker in line:
                    print(line)
                    break

    # settings and history, for the visual check of the rest of the app
    # back first closes any open panel, so keep going until the home screen is really there
    for _ in range(4):
        nodes = ui_nodes()
        if find(nodes, "اختر صورة", "Choose a photo") is not None:
            break
        adb("shell", "input", "keyevent", "4")
        time.sleep(2)
    shot("08_home.png")
    gear = find(ui_nodes(), "الإعدادات", "Settings")
    if gear is not None:
        tap(gear, "settings")
        time.sleep(2)
        shot("09_settings.png")
        adb("shell", "input", "keyevent", "4")
        time.sleep(2)
    else:
        results["warnings"].append("settings button not found on home")
    history = find(ui_nodes(), "السجل", "History")
    if history is not None:
        tap(history, "history")
        time.sleep(2)
        shot("10_history.png")
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)
    else:
        results["warnings"].append("history button not found on home")

    print("steps:", results["steps"])
    if results["fatal"]:
        sys.exit(1)
    print("OK: Lens AI opened a photo, applied Snapseed Natural, compared and saved it")


if __name__ == "__main__":
    main()
