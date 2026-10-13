"""Descarga los iconos Material Symbols Rounded que usa el rediseño y los
convierte a VectorDrawable en `app/src/main/res/drawable/`.

Por qué: `material-icons-core` solo trae el set esencial y las láminas usan el
lenguaje redondeado (FILL 0) de Material Symbols. En vez de añadir
`material-icons-extended` (decenas de MB), se generan solo los 100 y pico
iconos que la app usa de verdad, con el mismo pathData oficial.

Uso:  python tools/descargar_iconos_material.py
Re-ejecutable: los SVG se cachean en `tools/.cache-iconos/`.
"""

import re
import sys
import urllib.request
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
DESTINO = RAIZ / "app" / "src" / "main" / "res" / "drawable"
CACHE = RAIZ / "tools" / ".cache-iconos"
BASE = (
    "https://raw.githubusercontent.com/google/material-design-icons/master/"
    "symbols/web/{nombre}/materialsymbolsrounded/{archivo}_24px.svg"
)

# (nombre, variante): `outline` = FILL 0, `fill1` = FILL 1 (relleno).
ICONOS = [
    # Shell y acciones básicas
    ("arrow_back", "outline"),
    ("arrow_forward", "outline"),
    ("arrow_drop_down", "outline"),
    ("search", "outline"),
    ("more_vert", "outline"),
    ("close", "outline"),
    ("add", "outline"),
    ("check", "outline"),
    ("edit", "outline"),
    ("delete", "outline"),
    ("refresh", "outline"),
    ("star", "outline"),
    ("star", "fill1"),
    ("warning", "outline"),
    ("info", "outline"),
    ("settings", "outline"),
    ("lock", "outline"),
    ("share", "outline"),
    ("description", "outline"),
    ("open_in_new", "outline"),
    ("explore", "outline"),
    ("flag", "outline"),
    ("push_pin", "outline"),
    ("translate", "outline"),
    ("spellcheck", "outline"),
    ("palette", "outline"),
    ("tune", "outline"),
    ("swap_vert", "outline"),
    ("drag_indicator", "outline"),
    ("keyboard_arrow_up", "outline"),
    ("expand_more", "outline"),
    ("expand_less", "outline"),
    ("unfold_more", "outline"),
    ("segment", "outline"),
    ("apps", "outline"),
    ("cancel", "outline"),
    ("do_not_disturb_on", "outline"),
    ("clear_all", "outline"),
    ("content_copy", "outline"),
    ("save", "outline"),
    ("share_off", "outline"),
    # Audio y reproducción
    ("play_arrow", "outline"),
    ("play_arrow", "fill1"),
    ("pause", "fill1"),
    ("play_circle", "fill1"),
    ("pause_circle", "fill1"),
    ("skip_next", "outline"),
    ("skip_previous", "outline"),
    ("replay_10", "outline"),
    ("forward_30", "outline"),
    ("speed", "outline"),
    ("bedtime", "outline"),
    ("snooze", "outline"),
    ("graphic_eq", "outline"),
    ("equalizer", "outline"),
    ("high_quality", "outline"),
    ("headphones", "outline"),
    ("album", "outline"),
    ("queue_music", "outline"),
    ("playlist_add", "outline"),
    ("autoplay", "outline"),
    ("volume_up", "outline"),
    ("volume_down", "outline"),
    ("hearing", "outline"),
    ("record_voice_over", "outline"),
    ("mic", "outline"),
    ("voice_chat", "outline"),
    ("timer", "outline"),
    ("schedule", "outline"),
    ("history", "outline"),
    # Biblioteca y libros
    ("auto_stories", "outline"),
    ("menu_book", "outline"),
    ("book", "outline"),
    ("book_2", "outline"),
    ("local_library", "outline"),
    ("shelves", "outline"),
    ("library_books", "outline"),
    ("collections_bookmark", "outline"),
    ("folder_special", "outline"),
    ("folder", "outline"),
    ("folder_open", "outline"),
    ("label", "outline"),
    ("sell", "outline"),
    ("bookmark", "outline"),
    ("bookmark", "fill1"),
    ("bookmark_add", "outline"),
    ("bookmark_added", "outline"),
    ("bookmarks", "outline"),
    ("sticky_note_2", "outline"),
    ("note_add", "outline"),
    ("add_comment", "outline"),
    ("edit_note", "outline"),
    ("format_quote", "outline"),
    ("format_list_bulleted", "outline"),
    ("text_fields", "outline"),
    ("font_download", "outline"),
    ("format_bold", "outline"),
    ("format_italic", "outline"),
    ("format_h4", "outline"),
    ("markdown", "outline"),
    ("data_object", "outline"),
    ("file_open", "outline"),
    ("audio_file", "outline"),
    ("export_notes", "outline"),
    ("archive", "outline"),
    ("unarchive", "outline"),
    # Descargas y sincronización
    ("download", "outline"),
    ("download_done", "outline"),
    ("download_for_offline", "outline"),
    ("file_download", "outline"),
    ("cloud_download", "outline"),
    ("cloud_done", "outline"),
    ("cloud_queue", "outline"),
    ("cloud_sync", "outline"),
    ("cloud_upload", "outline"),
    ("upload_file", "outline"),
    ("sync", "outline"),
    ("sync_alt", "outline"),
    ("sync_saved_locally", "outline"),
    ("autorenew", "outline"),
    ("restart_alt", "outline"),
    # Estados de conversión y sistema
    ("check_circle", "outline"),
    ("check_circle", "fill1"),
    ("radio_button_unchecked", "outline"),
    ("radio_button_checked", "fill1"),
    ("done_all", "outline"),
    ("progress_activity", "outline"),
    ("pending", "outline"),
    ("hourglass_top", "outline"),
    ("bolt", "outline"),
    ("offline_bolt", "outline"),
    ("offline_pin", "outline"),
    ("verified", "outline"),
    ("memory", "outline"),
    ("devices", "outline"),
    ("phone_android", "outline"),
    ("storage", "outline"),
    ("hard_drive", "outline"),
    ("delete_sweep", "outline"),
    ("screen_lock_portrait", "outline"),
    ("notifications_active", "outline"),
    ("wifi", "outline"),
    ("wifi_off", "outline"),
    # Estadísticas, ajustes y varios
    ("bar_chart", "outline"),
    ("trending_up", "outline"),
    ("trending_flat", "outline"),
    ("local_fire_department", "outline"),
    ("date_range", "outline"),
    ("my_location", "outline"),
    ("dark_mode", "outline"),
    ("light_mode", "outline"),
    ("brightness_auto", "outline"),
    ("stars", "outline"),
    ("grade", "outline"),
    ("favorite", "outline"),
    ("favorite", "fill1"),
    ("arrow_forward_ios", "outline"),
    ("chevron_right", "outline"),
]

CABECERA = """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="960"
    android:viewportHeight="960">
    <group android:translateY="960">
"""


def descargar(nombre: str, variante: str) -> str:
    archivo = f"{nombre}_fill1" if variante == "fill1" else nombre
    CACHE.mkdir(parents=True, exist_ok=True)
    cacheado = CACHE / f"{nombre}_{variante}.svg"
    if cacheado.is_file():
        return cacheado.read_text(encoding="utf-8")
    url = BASE.format(nombre=nombre, archivo=archivo)
    with urllib.request.urlopen(url, timeout=30) as respuesta:
        svg = respuesta.read().decode("utf-8")
    cacheado.write_text(svg, encoding="utf-8")
    return svg


def a_vector(svg: str) -> str:
    paths = re.findall(r'<path[^>]*d="([^"]+)"', svg)
    if not paths:
        raise ValueError("sin <path d=...>")
    lineas = [CABECERA]
    for d in paths:
        d = re.sub(r"\s+", " ", d).strip()
        lineas.append(
            f"        <path\n"
            f'            android:fillColor="#FF000000"\n'
            f'            android:fillType="nonZero"\n'
            f'            android:pathData="{d}" />\n'
        )
    lineas.append("    </group>\n</vector>\n")
    return "".join(lineas)


def main() -> int:
    DESTINO.mkdir(parents=True, exist_ok=True)
    generados, fallos = 0, []
    for nombre, variante in ICONOS:
        sufijo = "_fill1" if variante == "fill1" else ""
        salida = DESTINO / f"ic_{nombre}{sufijo}.xml"
        try:
            salida.write_text(a_vector(descargar(nombre, variante)), encoding="utf-8")
            generados += 1
        except Exception as error:  # noqa: BLE001 - reporte y seguir
            fallos.append(f"{nombre} ({variante}): {error}")
    print(f"Generados: {generados} en {DESTINO}")
    if fallos:
        print("Fallos:")
        for fallo in fallos:
            print("  -", fallo)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
