package com.artur282.aurea.voz

import com.artur282.aurea.tts.KokoroSpanishVoices

/** Etiqueta legible del hablante Kokoro: su nombre de voz, no el indice crudo. */
internal fun etiquetaHablante(speakerId: Int?): String? =
    speakerId?.let { KokoroSpanishVoices.bySpeakerId(it)?.name ?: "Hablante $it" }
