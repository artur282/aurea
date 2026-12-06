package com.artur282.aurea.tts

/**
 * Identificador persistido de una voz instalada: paquete[:sid].
 *
 * Kokoro comparte un paquete para sus 3 hablantes, asi que su id siempre lleva
 * el sid (`kokoro-int8-multi-lang-v1_0:28`). VITS/Piper es monohablante: su
 * id canonico es solo el paquete (`vits-piper-es_ES-davefx-medium-int8`), que
 * equivale a `paquete:0`. Se acepta la forma con `:0` porque la metrica de
 * conversion persiste siempre el sid.
 *
 * Solo valida la forma: no comprueba que el paquete exista en disco ni que el
 * sid pertenezca al layout (eso lo decide [VoiceFiles.resolveIn]).
 */
data class VoiceId(val packageId: String, val speakerId: Int) {

    companion object {

        /** [raw] como id de voz, o null si esta vacio o mal formado. */
        fun parse(raw: String): VoiceId? {
            val separator = raw.indexOf(':')
            if (separator < 0) {
                if (raw.isEmpty() || raw.trim() != raw) return null
                return VoiceId(raw, TtsConfig.VITS_SPEAKER_ID)
            }
            val packageId = raw.substring(0, separator)
            if (packageId.isEmpty() || packageId.trim() != packageId) return null
            val speakerId = raw.substring(separator + 1).toIntOrNull() ?: return null
            if (speakerId < 0) return null
            return VoiceId(packageId, speakerId)
        }
    }
}
