"""Genera la marca de Audilibros desde el arte original.

Fuente: `pantallas/logo/Gemini_Generated_Image_7noa6m7noa6m7noa.jpg` (2048²,
libro abierto dorado sobre un cuadrado redondeado negro y fondo blanco).

Salidas:
  - `drawable-nodpi/logo_audilibros.png`  → arte recortado y sin fondo, para la
    cabecera de la Biblioteca (se funde con la superficie oscura).
  - `drawable/ic_launcher_foreground.png` → arte centrado al 60 % del lienzo
    108 dp (zona segura del icono adaptativo).
  - `drawable/ic_launcher_monochrome.png` → silueta para los iconos temáticos.
  - `mipmap-*/ic_launcher[_round].png`     → respaldo para lanzadores antiguos.
  - `values/ic_launcher_background.xml`    → color de fondo del adaptativo.

Uso:  python tools/generar_marca.py
"""

from pathlib import Path

from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
ORIGEN = RAIZ / "pantallas" / "logo" / "Gemini_Generated_Image_7noa6m7noa6m7noa.jpg"
RES = RAIZ / "app" / "src" / "main" / "res"

FONDO_MARCA = (0x12, 0x10, 0x0D)
UMBRAL_NEGRO = 110  # por debajo, el píxel es fondo negro o el halo del cuadrado
UMBRAL_BLANCO = 242  # por encima, el píxel es el marco blanco del JPEG
UMBRAL_ALFA = 40  # alfa por debajo del cual el píxel es resto de sombra
LANCZOS = Image.Resampling.LANCZOS

DENSIDADES_LEGACY = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def recorte_cuadrado(imagen: Image.Image) -> Image.Image:
    """Recorta el cuadrado redondeado ignorando el marco blanco del JPEG."""
    ancho, alto = imagen.size
    pixeles = list(imagen.convert("RGB").getdata())
    x0, y0, x1, y1 = ancho, alto, 0, 0
    for indice, (r, g, b) in enumerate(pixeles):
        if r > 235 and g > 235 and b > 235:
            continue
        x, y = indice % ancho, indice // ancho
        x0, y0 = min(x0, x), min(y0, y)
        x1, y1 = max(x1, x), max(y1, y)
    lado = max(x1 - x0, y1 - y0)
    centro_x, centro_y = (x0 + x1) // 2, (y0 + y1) // 2
    mitad = lado // 2 + 2
    return imagen.crop(
        (centro_x - mitad, centro_y - mitad, centro_x + mitad, centro_y + mitad)
    )


def con_alfa_limpia(
    imagen: Image.Image, cortar_negro: bool, cortar_blanco: bool
) -> Image.Image:
    """Pone alfa 0 al negro (fondo del arte) y/o al blanco (marco del JPEG)."""
    rgba = imagen.convert("RGBA")
    salida = []
    for r, g, b, _ in list(rgba.getdata()):
        brillo = max(r, g, b)
        minimo = min(r, g, b)
        if cortar_blanco and minimo >= UMBRAL_BLANCO:
            salida.append((r, g, b, 0))
        elif cortar_negro and brillo <= UMBRAL_NEGRO:
            salida.append((r, g, b, 0))
        elif cortar_negro:
            alpha = min(
                255, int((brillo - UMBRAL_NEGRO) * 255 / (255 - UMBRAL_NEGRO) * 1.35)
            )
            salida.append((r, g, b, alpha))
        else:
            salida.append((r, g, b, 255))
    limpia = Image.new("RGBA", rgba.size)
    limpia.putdata(salida)
    # Los restos de sombra del JPEG quedan con alfa muy bajo: fuera.
    limpia.putalpha(
        limpia.getchannel("A").point(lambda valor: 0 if valor < UMBRAL_ALFA else valor)
    )
    return limpia


def silueta(arte: Image.Image, color=(0, 0, 0, 255)) -> Image.Image:
    """Silueta opaca a partir del canal alfa (para el icono monocromo)."""
    salida = Image.new("RGBA", arte.size, color)
    salida.putalpha(arte.getchannel("A"))
    return salida


def afinar_alfa(imagen: Image.Image) -> Image.Image:
    """Vuelve a cortar el alfa bajo tras un resize (evita anillos de LANCZOS)."""
    imagen.putalpha(
        imagen.getchannel("A").point(lambda valor: 0 if valor < UMBRAL_ALFA else valor)
    )
    return imagen


def sobre_lienzo(arte: Image.Image, lado: int, fraccion: float) -> Image.Image:
    """Centra [arte] en un lienzo transparente al [fraccion] del lado."""
    lienzo = Image.new("RGBA", (lado, lado), (0, 0, 0, 0))
    objetivo = int(lado * fraccion)
    escala = min(objetivo / arte.width, objetivo / arte.height)
    redimensionado = arte.resize(
        (max(1, int(arte.width * escala)), max(1, int(arte.height * escala))),
        LANCZOS,
    )
    lienzo.paste(
        redimensionado,
        ((lado - redimensionado.width) // 2, (lado - redimensionado.height) // 2),
        redimensionado,
    )
    return lienzo


def redondo(imagen: Image.Image) -> Image.Image:
    """Aplica máscara circular a un icono cuadrado."""
    lado = imagen.width
    mascara = Image.new("L", (lado * 4, lado * 4), 0)
    ImageDraw.Draw(mascara).ellipse((0, 0, lado * 4 - 1, lado * 4 - 1), fill=255)
    mascara = mascara.resize((lado, lado), LANCZOS)
    cuadrado = imagen.copy()
    cuadrado.putalpha(mascara)
    return cuadrado


def main() -> None:
    original = Image.open(ORIGEN)
    cuadrado = recorte_cuadrado(original)

    arte = con_alfa_limpia(cuadrado, cortar_negro=True, cortar_blanco=True)
    caja = arte.getbbox()
    arte_recortado = arte.crop(caja) if caja else arte

    destino_logo = RES / "drawable-nodpi" / "logo_audilibros.png"
    destino_logo.parent.mkdir(parents=True, exist_ok=True)
    afinar_alfa(arte_recortado.resize((512, 512), LANCZOS)).save(destino_logo)

    lienzo = afinar_alfa(sobre_lienzo(arte_recortado, 432, 0.60))
    drawable = RES / "drawable"
    drawable.mkdir(parents=True, exist_ok=True)
    lienzo.save(drawable / "ic_launcher_foreground.png")
    afinar_alfa(silueta(lienzo)).save(drawable / "ic_launcher_monochrome.png")
    # La notificación de Media3 usa `R.drawable.media3_notification_small_icon`;
    # el merge de recursos permite pisarla con la silueta de la marca.
    afinar_alfa(silueta(lienzo)).resize((96, 96), LANCZOS).save(
        drawable / "media3_notification_small_icon.png",
    )

    icono_legacy = con_alfa_limpia(cuadrado, cortar_negro=False, cortar_blanco=True)
    for densidad, lado in DENSIDADES_LEGACY.items():
        carpeta = RES / f"mipmap-{densidad}"
        carpeta.mkdir(parents=True, exist_ok=True)
        icono = icono_legacy.resize((lado, lado), LANCZOS)
        icono.save(carpeta / "ic_launcher.png")
        redondo(icono).save(carpeta / "ic_launcher_round.png")

    valores = RES / "values"
    valores.mkdir(parents=True, exist_ok=True)
    (valores / "ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<resources>\n"
        '    <color name="ic_launcher_background">#12100D</color>\n'
        "</resources>\n",
        encoding="utf-8",
    )
    print("Marca generada en", RES)


if __name__ == "__main__":
    main()
