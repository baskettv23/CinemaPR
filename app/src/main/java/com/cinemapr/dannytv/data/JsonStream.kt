package com.cinemapr.dannytv.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.Reader

/** Lector JSON por partes: recorre un arreglo de objetos sin cargarlo entero en memoria. */
object JsonStream {
    fun objects(reader: Reader, wanted: Set<String>, onObject: (Map<String, String>) -> Unit) {
        val jr = JsonReader(reader)
        jr.isLenient = true
        if (jr.peek() != JsonToken.BEGIN_ARRAY) {
            jr.skipValue()
            return
        }
        jr.beginArray()
        while (jr.hasNext()) {
            if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                jr.skipValue()
                continue
            }
            jr.beginObject()
            val m = HashMap<String, String>(8)
            while (jr.hasNext()) {
                val name = jr.nextName()
                if (name !in wanted) {
                    jr.skipValue()
                    continue
                }
                when (jr.peek()) {
                    JsonToken.STRING, JsonToken.NUMBER -> m[name] = jr.nextString()
                    JsonToken.BOOLEAN -> m[name] = jr.nextBoolean().toString()
                    else -> jr.skipValue()
                }
            }
            jr.endObject()
            onObject(m)
        }
        jr.endArray()
    }
}
