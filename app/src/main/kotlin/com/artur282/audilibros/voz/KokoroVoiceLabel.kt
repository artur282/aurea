package com.artur282.audilibros.voz

import com.artur282.audilibros.tts.KokoroSpanishVoices

/** Etiqueta legible del hablante Kokoro: su nombre de voz, no el indice crudo. */
internal fun etiquetaHablante(speakerId: Int?): String? =
    speakerId?.let { KokoroSpanishVoices.bySpeakerId(it)?.name ?: "Hablante $it" }
