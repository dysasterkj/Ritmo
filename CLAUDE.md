# Ritmo — notas para Claude Code

App Android (Kotlin + Jetpack Compose) de música en streaming para uso personal. Paquete: `com.kjota.ritmo`. Interfaz en español.
Catálogo = YouTube, a través de yt-dlp (youtubedl-android). Sin cuentas, sin anuncios, sin analítica.

## Estado
El entorno de Claude no tiene Android SDK ni Maven: el código se compila con GitHub Actions (push → workflow "Compilar APK" → Release).
Cada cambio se prueba así; el usuario instala el APK y reporta con capturas.

## Cómo funciona
- Búsqueda / "radio": `engine/YouTube.kt` usa `ytsearch25:<texto>` y `watch?v=ID&list=RDID` con `--flat-playlist -J`.
- Reproducción: `player/PlaybackService.kt` (Media3 `MediaSessionService` + ExoPlayer). Cada canción es el URI `ritmo:<id>`;
  un `ResolvingDataSource` lo convierte en archivo local (si está descargada) o en la URL directa que da `yt-dlp -g`.
  Las URLs se cachean 3 h (`YouTube.urlCache`) y se precarga la siguiente canción.
- Descargas: `download/Downloads.kt` (cola + progreso) y `DownloadService.kt` (primer plano, una por una) → `filesDir/music/<id>.<ext>`.
- Biblioteca (favoritas, descargas, recientes, playlists): `data/Library.kt`, JSON en `filesDir/library.json`.
- UI: `ui/Glass.kt` (aurora + `Modifier.glass()` / `glassBar()`), pantallas en `ui/*Screen.kt`, `RitmoRoot.kt` (navegación y mini reproductor).
- Letras: `engine/Lyrics.kt` consulta LRCLIB (`/api/search`), limpia el título de YouTube, elige por duración (±12 s) y prefiere letra con tiempos (LRC).
  Caché en `cacheDir/lyrics`. Panel en `PlayerScreen.kt` (`LyricsPanel`): resalta la línea actual y tocar una línea salta a ese momento.
- Mix DJ (v2, pre-roll): en `PlaybackService` hay DOS ExoPlayer (misma sesión de audio). ~10 s antes de la mezcla la "cola" (`tail`) carga la MISMA canción y la sigue en silencio, sincronizada (`ensurePreroll`); al empezar (`startMix`) sube a volumen 1 y el principal salta a la siguiente en silencio. Curvas: `mix_curve` 0 suave (seno/coseno), 1 corte rápido, 2 lineal. Estado visible en `player/MixBus.kt`. Descripción anterior:
  DOS ExoPlayer. Con "mix_on" (Prefs) activo y quedando ≤ `mix_sec` s, el principal salta a la siguiente
  canción (volumen sube, curva seno) y el segundo (`tail`) sigue el final de la anterior (baja, coseno). `ticker` cada 80 ms durante la mezcla.
  Un salto manual del usuario durante la mezcla la cancela (`expectTransition`).
- Importar playlists: `engine/Importer.kt`. YouTube/YT Music directo; Spotify vía página embed (`__NEXT_DATA__` → `trackList`, máx. ~100);
  Deezer vía api.deezer.com; SoundCloud/Bandcamp/otros vía yt-dlp `--flat-playlist`; texto "Artista - Canción". Lo que no es YouTube se busca
  en YouTube (3 en paralelo, se elige la duración más parecida). También entra por "Compartir" (intent SEND en el manifest).
- `MainViewModel` conecta la UI con el reproductor mediante `MediaController`.

- Ecualizador: `player/AudioFx.kt` (Equalizer + BassBoost + LoudnessEnhancer sobre la sesión de audio compartida; valores en Prefs `eq_on`, `eq_b<i>`, `bass`, `loud`). Pantalla `ui/EqualizerScreen.kt`.
- Calidad: yt-dlp `-f bestaudio/best` (Opus ~160 kbps si existe) para streaming y descargas.
- Inicio: `PullToRefreshBox`; cada refresh arma estantes distintas (pools en `MainViewModel`, chips de ánimo, "Porque escuchaste…").
- Reproductor: el host en `RitmoRoot` arrastra el reproductor verticalmente (gesto + nestedScroll) para minimizarlo; NavBar = vidrio líquido con "gota" (lente con resorte, onda al tocar).

## Reglas heredadas de Bajalo (no cambiar sin motivo)
- `android:extractNativeLibs="true"` y `useLegacyPackaging = true` (necesarios para yt-dlp/Python). `minSdk = 29`.
- Versiones: AGP 8.7.3, Gradle 8.9, Kotlin 2.0.21, Compose BOM 2024.12.01, Coil 2.7.0, youtubedl-android 0.18.1, Media3 1.5.0.
- No agregar SDKs de publicidad ni telemetría. No implementar nada para saltarse DRM.
- Si YouTube deja de responder: actualizar yt-dlp (Ajustes → "Actualizar motor ahora"; también se actualiza solo cada 24 h).

## Video y TV
- Reproductor con selector superior de 3 modos (carátula / letra / video, como YouTube Music) en `ui/PlayerScreen.kt` (`ModeToggle`). Los pills de abajo son solo Mix DJ, Ecualizador, Descargar y Playlist.
- `ui/VideoScreen.kt`: `rememberVideoState(vm)` crea un ExoPlayer de video SOLO mientras el modo Video (o su pantalla completa) está activo; `VideoInline` (16:9 dentro del reproductor) y `VideoFullScreen` comparten el mismo `VideoState`. El audio se pausa y se retoma con `vm.endVideo`.
- TV: manifest leanback, `tvClickable` (borde de foco), columna máx. 640dp. Layout propio de TV (`TvScreens.kt`) y miniaturas 16:9 (`VideoCard`) ya existen.

## Actualizaciones
`update/Updater.kt` consulta `releases/latest` de `dysasterkj/Ritmo` (el repo debe ser público), compara el último número del tag `v1.0.N` con `versionCode`, descarga a `cacheDir/updates` e instala con FileProvider (`REQUEST_INSTALL_PACKAGES`). Ajustes → Actualizaciones, y aviso en Inicio.

## Modo auto
`ui/CarScreen.kt`: pref `car_mode` (Ajustes o icono en Inicio); MainActivity muestra CarScreen en lugar de RitmoRoot. Horizontal forzado, botones grandes, se adapta a media pantalla (split con Waze). Botón Waze usa FLAG_ACTIVITY_LAUNCH_ADJACENT (solo sirve si ya está en pantalla dividida). TV: `ui/TvScreens.kt` (TvRoot) cuando `isTv()`.

## Widgets
`widget/Widgets.kt`: 3 tamaños (Small 2x1, Medium 4x2, Large 4x4) con RemoteViews; `WidgetUpdater` se alimenta desde PlaybackService (onEvents) y `WidgetReceiver` controla el reproductor con MediaController (play/pausa, siguiente, anterior, favorita, Favoritas, Recientes).

## Ideas pendientes
Cola visible, temporizador de apagado, caché de portada de Inicio sin conexión, importar playlists privadas de Spotify (requeriría login), beat-matching real en el Mix DJ.

## Gustos, cola y efectos (v1.0.x reciente)
- `data/Taste.kt`: 👎 bloquea canción + artista; palabras bloqueadas editables (Ajustes → Filtro de contenido); palabras extra si la semilla es de "despertar". Filtra el radio (`maybeExtendWithRadio`) y las estantes de Inicio. No filtra las búsquedas.
- Cola: `MainViewModel.queue` (QueueState) + `ui/QueueSheet.kt` (ModalBottomSheet "A continuación", se abre arrastrando el asa inferior del reproductor). El radio se encadena desde la ÚLTIMA canción para mantener ≥15 por delante, máx. 2 por artista, sin títulos repetidos.
- `AudioFx`: una cadena de efectos (EQ/Bass/Loudness) por ReproductorExo (cada uno su sesión de audio); antes compartían sesión y el limitador bombeaba durante el Mix DJ.

## Novedades (artista, temporizador, caché, BPM)
- `ui/ArtistScreen.kt`: página de artista (Dialog a pantalla completa): populares, álbumes (`YouTube.artistAlbums`/`playlistTracks`), reproducir/mezclar/no recomendar.
- `player/SleepTimer.kt`: temporizador de apagado (minutos o al terminar la canción, con fade). Chip "Temporizador" en el reproductor.
- Inicio sin conexión: `filesDir/home_cache.json` (`shelvesFromCache` en MainViewModel, declarado ANTES de `init`).
- Playlists: renombrar y reordenar (`Library.renamePlaylist`, `movePlaylistTrack`) en `CollectionScreen`.
- Mix DJ: `engine/Bpm.kt` (BPM vía Deezer) + `mixRatio` en PlaybackService (±10 % con setPlaybackSpeed); pref `mix_beat`. Es aproximado, no alinea el compás.
- Widget "Buscar": extra `open_search` → `vm.openSearch` → RitmoRoot abre la pestaña Búsqueda.
- Letras: LRCLIB `/api/get` → `/api/search` → respaldo lyrics.ovh (sin tiempos).

## Instalar en el TV
Enlace corto (apunta a la última versión): https://is.gd/ritmo2 → https://github.com/dysasterkj/Ritmo/releases/latest/download/Ritmo.apk (se usa en la app Downloader del TV).

## TV y perfiles (nov 2026)
- TV: sin Mix DJ ni ecualizador (UI oculta y mixEnabled=false en TV). Al salir de la app (onStop) se pausa el audio; foco azul (#2979FF). Al dar play (`vm.userPlay`) abre el reproductor en modo video; "A continuación" (cola) abajo; botón "Pantalla apagada" (overlay negro, cualquier tecla lo quita); sin ecualizador en TV. Con overlays abiertos el fondo usa `focusProperties { canFocus = false }`. `tvClickable` = foco con escala, relleno y borde verde+blanco. Video en TV parte en 720p.
- Perfiles locales: `data/Profiles.kt` (lista en SharedPreferences "ritmo_profiles"; p0 usa las carpetas de siempre, los demás `filesDir/profiles/<id>`). Cada perfil: library.json, taste.json, last_session.json, home_cache.json. Cambiar de perfil reinicia la app. En TV, selector "¿Quién escucha?" al abrir si hay más de uno. Ajustes → Perfiles.
- Inicio: chip "En ruta" (mood 6, para manejar). Recarga: PullToRefreshBox con indicador propio que baja el contenido. Cola: solo por deslizamiento, reposo en 0 / 0.6 (QUEUE_HALF) / 1 (`queueSnap`).
- Transiciones suaves: carátula (AnimatedContent zoom+fade), fondo (Crossfade), título, cola (`queueAnim()` tween 560 ms, no spring). Deslizar la carátula = siguiente/anterior.
- Búsqueda (formato YouTube Music): "Búsquedas recientes" = fila horizontal de portadas cuadradas (últimas 10 canciones) + lista de textos buscados (icono reloj, flecha para rellenar). `data/SearchHistory.kt` guarda las últimas 10 canciones elegidas desde la búsqueda (miniaturas) en `search_tracks.json` por perfil; se muestran al escribir o con el campo vacío.
- Pendiente: transmitir a Chromecast/Google TV (Google Cast: media3-cast + play-services-cast-framework).

## Disco, onda, luces y Android Auto (dic 2026)
- `player/AudioLevels.kt`: `LevelAnalyzer` (AudioProcessor pass-through en el ExoPlayer principal) mide graves/medios/agudos → `AudioLevels`. Sin micrófono ni FFT.
- `ui/Visuals.kt`: `DiscCover` (carátula como CD que gira; arrastrar = DJ, busca hacia atrás/adelante, es seek, no scratch real; sin portada = CD clásico), `WaveBar` (progreso en ondas que reaccionan al audio), `AmbientLights` (modos Neutro → Chimenea → Fiesta, pref "ambient", colores de la portada vía `CoverPalette`), `skipSwipe` (deslizar fuera del disco = siguiente/anterior).
- Transiciones: disco/mini/cola ligados a `closed` y `qFrac` (paralaje), spring críticamente amortiguado.
- Android Auto: `PlaybackService` es `MediaLibraryService` (raíz Recientes/Favoritas/Descargas/Playlists, `onSetMediaItems` expande la lista que se mira, botón ❤ por comando `ritmo.like`). `res/xml/automotive_app_desc.xml` + meta-data `com.google.android.gms.car.application`. Al ser APK instalado a mano, Android Auto requiere "Fuentes desconocidas" (modo desarrollador). Sin probar en auto real.

## Inicio ampliado, moods, widget CD y respaldo (dic 2026)
- Inicio (mood 0) fija 3 estantes: "Nuevos lanzamientos" y dos "Ranking · …" (se dibujan numerados en columnas, `RankingRow`). Rejilla "Estados de ánimo y momentos" tras el hero.
- Estados de ánimo propios: `data/Moods.kt` (moods.json por perfil), chip "+ Crear" y tile "Crear el tuyo"; pulsación larga en un chip propio = borrar. Índices: 0..6 fijos, 7+ propios (`moodChips.size + k`).
- `MiniDisc` (Visuals.kt): CD redondo que gira en el mini reproductor y en la fila mini de la cola. Icono de luces = `ic_disco_ball` con tooltip por pulsación larga.
- Widget: la carátula es un CD redondo (`WidgetUpdater.cd`); gira redibujando ~2,5 veces/s solo mientras suena y la pantalla está encendida (`partiallyUpdateAppWidget`); en pausa queda quieto.
- Respaldo: `data/Backup.kt` (JSON único con library/taste/moods/búsquedas/prefs). Ajustes → Respaldo: compartir (correo/Drive vía FileProvider `cache/backup`), guardar en el teléfono (SAF) y restaurar (reinicia con `Profiles.restart`). No incluye audio.
- Letra: icono de expandir dentro del panel → `LyricsFullScreen` con pills "Compartir" y "Traducir" (`ui/LyricsTools.kt`). Traducción: `engine/Translator.kt` (endpoint gratuito de Google Translate, sl=auto → es, caché por canción; muestra la traducción bajo cada línea). Compartir: elegir hasta 6 líneas → tarjeta (portada, colores) capturada con `rememberGraphicsLayer` → PNG en `cache/share` → hoja de compartir.

## Encabezado, icono y carga de Inicio (dic 2026)
- Inicio abre con `home_cache.json` y NO vuelve a buscar solo (solo si no hay caché o es de una versión sin "Nuevos lanzamientos"). El indicador superior sale solo al deslizar (`manualRefresh`).
- Encabezado: logo GIF animado `assets/ritmo_logo.gif` (coil-gif, `ImageDecoderDecoder` en `RitmoApp`) + modo auto + ajustes + `ProfileAvatar` (inicial del perfil, menú para cambiar de perfil).
- Icono: adaptativo, primer plano `drawable-nodpi/ic_launcher_foreground.png` (arte al 62 %) sobre fondo negro; PNG clásicos en `mipmap-*dpi`.

## Ajustes ampliados, perfiles con foto, fiesta (dic 2026)
- 👎: `Taste` guarda `meta` (id → título/artista); Ajustes → Filtro de contenido muestra la lista con "Quitar 👎" (`dislikedList/undislike`; `fillMissing` rellena títulos antiguos con oEmbed).
- Almacenamiento: barra (Ritmo / otros / libre vía StatFs), carpeta privada `filesDir/music`, lista de canciones con tamaño y "Borrar".
- Respaldo: `Backup.markSaved/lastInfo` (prefs "ritmo_backup") muestra fecha y lugar del último respaldo; SAF se muestra con ruta legible.
- Perfiles: foto en `filesDir/avatars/<id>.jpg` (256 px, recorte cuadrado), diálogo Editar (nombre, foto, eliminar); `ui/ProfileFace.kt` se usa en Ajustes y en el avatar de Inicio.
- Widget: CD estático (sin giro). Bola disco (`LightsButton`): se mece como péndulo solo con luces activas.
- Reproductor compacto: `compact` = alto de ventana < 600 dp (pantalla dividida): controles chicos, sin chips extra, el disco/letra/video se ajusta al alto disponible (`BoxWithConstraints`).
- Tocar el logo de Inicio abre `ui/PartyOverlay.kt` (rayos, reflectores, confeti, eslogan aleatorio, ~5 s).
- Chip de ánimo activo se muestra primero en la fila; al cambiar vuelve a su sitio.
- Pantalla dividida: el reproductor compacto oculta los chips (Me gusta/No me gusta suben a la fila superior); `CarScreen` en ventana chica ya no hace scroll: título arriba, carátula flexible, barra y 5 botones (favorita, anterior, play, siguiente, repetir).
- Video descargable aparte del audio: `Downloads.enqueueVideo` (cola/progreso propios: `videoProgress`, `videoDone`) → `DownloadService.downloadVideo` (yt-dlp + ffmpeg, mp4 a la calidad de Ajustes → Video) → `PublicFiles.save` a Películas/Ritmo (MediaStore). Chip "Descargar video" en modo Video. Se agregó la dependencia `youtubedl-android:ffmpeg` (init en `Engine`).
- `data/PublicFiles.kt`: copias públicas (Música/Ritmo, Películas/Ritmo) y `openFolder` (explorador de archivos). Ajustes → Almacenamiento: copiar canciones y abrir carpetas. El audio original sigue privado en `filesDir/music`.
- Respaldo: `Backup.describe` da ruta legible (nombre real, no el id del selector) y carpeta; botón "Abrir carpeta del respaldo".
- Modo auto: `CarScreen` tiene selector carátula/letra/video (`ModeToggle`, estado local `mode`; video con `rememberVideoState`, play/seek van al video) y carátula redonda `DiscCover` que gira.
- Perfiles: `ui/ProfileFace.kt` (`AvatarView`, `ProfileFace`, `ProfileDialog` para crear/editar: letra, foto, íconos, símbolos; spec en prefs `av_<id>`). Mini reproductor: botón X = `vm.closePlayer()` (detiene, vacía la cola y borra la sesión guardada).
- Tocar el logo de Inicio también llama `vm.playRandom()` (canción al azar de favoritas/descargas/recientes/Inicio).
- Descargadas (LibraryScreen): icono de carpeta con menú: abrir carpeta de música (copia lo nuevo a Música/Ritmo y la abre) o de videos.

## Descargas con opciones y modo auto (dic 2026)
- Todo "Descargar" llama `vm.askDownload(tracks, video)` → `ui/DownloadDialog.kt` (`DownloadHost`, en RitmoRoot y CarScreen): Audio/Video, **Offline** (privado: `filesDir/music`, o `filesDir/videos` vía `Library.videoFile`, suena/ve sin conexión), **Local** (archivo público Música/Ritmo o Películas/Ritmo; pide formato y calidad) o **Ambos**. `vm.startDownload` encola: audio offline por la cola de siempre, el resto como `Downloads.Opts/Job` (`enqueueJob`, `DownloadService.downloadJob`, claves de progreso "v:<id>"/"a:<id>"). Local audio usa `-x --audio-format` (ffmpeg). Playlists/álbumes/artista descargan todo con el mismo diálogo.
- VideoScreen prefiere el video offline si existe. Letra: adelanto 600 ms y línea activa centrada según el alto real. CarScreen: letra y video a pantalla completa (`LyricsFullScreen`/`VideoFullScreen`).
- ❤ = Favorita (`Library.liked`, lista "Favoritas", auto-descarga). 👍 = Me gusta (`Library.thumbs`, solo alimenta recomendaciones/pools, no es favorita). 👎 quita ambas.
- `ui/Hints.kt`: `IconButton`/`Icon` propios (mismo paquete, NO importar los de material3 en ui/*.kt) con tooltip por pulsación larga usando la `contentDescription`.
- `GlassDialog/GlassPrimary/GlassGhost` (DownloadDialog.kt): estilo de ventanas emergentes; usado en DownloadHost y PlaylistPicker.
- Ajustes → Almacenamiento: "Abrir canciones descargadas" abre Música/Ritmo (ya no copia).
- `ui/SongMenu.kt`: menú único de canción (estilo YouTube Music) usado por TrackRow, VideoCard y la cola (`queueIndex`): tiles (a continuación / playlist / compartir), mix, fila, video, descargar, álbum (`ArtistScreen(openAlbum=…)`), artista, `CreditsScreen` (`YouTube.songInfo`: yt-dlp -J, créditos sacados de la descripción "Provided to YouTube by…"), fijar acceso directo (acción `com.kjota.ritmo.PLAY` en MainActivity), `SleepDialog`. No hay "Denunciar".
- Pref `thumb_dl` (Ajustes → "Descargar mis Me gusta"): 👍 baja la canción offline (`vm.toggleThumb`). Inicio tiene estante "Te gustaron" (`lib.thumbs`).
- `AlertDialog` y `DropdownMenu` de ui/ son versiones propias (vidrio) en DownloadDialog.kt: no importar los de material3.

## Ajustes, logo en tarjeta, Denunciar (dic 2026)
- `SettingsCard`: ícono emoji (`cardIcon`) + título; si el subtítulo pasa de 60 caracteres se muestra enlace subrayado "Explicación" que abre `GlassDialog`; los datos cortos (versión, tamaño) quedan visibles.
- Tarjeta de compartir letra: logo `drawable-nodpi/ritmo_logo_share.png` (primer fotograma del GIF) abajo a la izquierda.
- SongMenu "Denunciar": abre watch?v=ID en YouTube (no hay reporte propio).
- Descarga automática solo con 👍 (prefs `thumb_dl`, `thumb_dl_asked`, diálogo de primera vez). Tooltips: `Tip`/`TipHost`/`tipClickable`; `tvClickable(shape, tip, onClick = …)` siempre con `onClick =` nombrado.
- Versión de pista sin intro: `YouTube.audioTwin` busca primero en YouTube Music "Canciones" (`InnerTube.musicSongs`) y luego yt-dlp.
- Novedades: el workflow usa el mensaje del último commit (sin trailers) como notas del Release; `Updater.State.installedNotes` + enlace "Ver qué cambió…" en Ajustes → Actualizaciones. Escribir mensajes de commit en español, con viñetas legibles para el usuario.
- TV: el reproductor muestra por defecto el disco (`DiscCover`, pref `tv_disc`); botón álbum alterna con carátula 16:9.
- Modo auto/TV: barra de ondas `WaveBar` (en vez de Slider/LinearProgress), luces ambientales (`AmbientLights` + `LightsButton`, pref "ambient" compartida) y en modo auto botón para girar vertical/horizontal (pref `car_vertical`, `SystemUi(portrait=…)`).
- Tamaño (dic 2026): el workflow compila `assembleRelease` (R8 + shrinkResources, firmado con la llave de siempre) con `splits.abi`: `Ritmo.apk` = arm64 (enlace del TV), `Ritmo.armv7.apk` = 32 bits. `Updater` elige el asset por `Build.SUPPORTED_ABIS` (nombre contiene "arm64"/"armv7"). Reglas R8 en `proguard-rules.pro`: si algo falla solo en release (yt-dlp, Media3, widgets), revisar ahí primero. Requisitos en README y Ajustes → "Requisitos del dispositivo". No se quitó ffmpeg (pendiente: descarga bajo demanda).
- Orden de assets: el actualizador viejo (≤1.0.93) toma el PRIMER .apk de la lista (orden alfabético), por eso el arm64 versionado ("Ritmo-vN-arm64.apk") debe ir antes que cualquier armv7; el armv7 genérico se llama `Ritmo.armv7.apk`.

## Firma (dic 2026)
La llave de firma ya NO está en el repo. El workflow la decodifica del secreto `RITMO_KEYSTORE_B64` (PKCS12, alias `ritmo`) con la contraseña `RITMO_KS_PASS` y la pasa a Gradle por `RITMO_KS_FILE`/`RITMO_KS_PASS`. La llave antigua (`app/ritmo.keystore`, contraseña pública en el historial) quedó eliminada y no sirve para firmar. Quien instaló antes del cambio de llave debe desinstalar y reinstalar una vez. Si se pierde la llave nueva, no se puede actualizar sobre las instalaciones existentes: guardar copia privada.

## Respaldo v2 (dic 2026)
`Backup.build` versión 2: guarda TODOS los perfiles (`profiles[]`: id, nombre, `spec` del avatar, foto en base64 y sus json) + `current` + prefs. `restore` aplica cada perfil en su carpeta (`Profiles.dirOf`) y llama `Profiles.mergeRestored` (los del respaldo pisan por id, los locales que no están se conservan, p0 primero, vuelve el perfil activo del respaldo). Respaldos v1 (solo `files`) se siguen aceptando y solo afectan al perfil activo.

## Versión PC (dic 2026)
`desktop/`: app Electron para Windows (HTML/CSS/JS en `renderer/`, proceso principal `main.js` con yt-dlp.exe y ffmpeg.exe en `resources/bin`). Workflow `desktop.yml` → release `desktop-v1.0.N` con `Ritmo-Setup.exe` (no es "latest"; el de Android sigue con `v1.0.*`). Mismo formato de respaldo v2 que el teléfono. Widgets flotantes (s/m/l, `renderer/widget.html`, `js/widgets.js`, bandeja del sistema). No incluye modo auto, TV, Android Auto ni Chromecast. Nunca probado contra YouTube real en el entorno de Claude: reportar fallos con capturas.
