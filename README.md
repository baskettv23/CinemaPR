# DannyTv 🍿 (CinemaPR)

Reproductor IPTV para **Android y Android TV** con estilo Netflix, en naranja y cian neón.

## Funciones
- **Listas IPTV**: M3U/M3U8, Xtream Codes (en vivo, películas, series con episodios) y **portales MAC** (Stalker/Ministra).
- **TMDB**: inicio estilo Netflix con banner, tendencias, populares, fichas, temporadas y episodios.
- **Addons** compatibles con Stremio (Cinemeta, Torrentio, etc.): catálogos y enlaces.
- **Real-Debrid** (login con código para TV o token) y **TorBox** (API key) para reproducir enlaces torrent.
- **Plugins**: coincidencias IPTV, control parental, zapping de canales, catálogos de addons y paquetes JSON que instalan listas + addons de una vez.
- **Reproductor** ExoPlayer (Media3): HLS, DASH, TS, MP4, MKV, pistas de audio, subtítulos, velocidad, relación de aspecto, reanudar, zapping con CH+/CH−, reproductor externo opcional.
- **Mi lista**, **Continuar viendo**, **búsqueda** global.
- **Actualización** automática desde las Releases de este repo.

## Compilar
Cada push a `main` compila el APK con GitHub Actions y lo publica en **Releases** (`DannyTv-v1.0.N.apk`). La app busca ahí las actualizaciones.

> El APK se firma con `app/dannytv.jks` (incluido en el repo) para que las actualizaciones se instalen encima. Como el repo es público, cualquiera con ese archivo podría firmar un APK con la misma firma.

## Formato de plugin (.json)
```json
{
  "name": "Mi pack", "version": "1.0", "author": "Danny",
  "sources": [
    {"type": "m3u", "name": "Lista", "url": "http://.../lista.m3u"},
    {"type": "xtream", "name": "Servidor", "url": "http://host:puerto", "user": "u", "pass": "p"},
    {"type": "mac", "name": "Portal", "url": "http://host:puerto/c/", "mac": "00:1A:79:XX:XX:XX"}
  ],
  "addons": ["https://torrentio.strem.fun/manifest.json"]
}
```

DannyTv no incluye contenido: tú agregas tus propias listas y servicios.
