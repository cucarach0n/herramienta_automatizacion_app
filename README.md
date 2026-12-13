# App Android — PRONABEC SMS Notificador (`PROYECTO_WEB/APP`)

Aplicación nativa Android (**Kotlin + Jetpack Compose**) conectada al Backend NestJS (`https://sgdtools.soporgram.com`) para:
1. Descargar la cola SMS de cada Marco de Trabajo / Lote Excel (Columna I, tomando automáticamente el primer celular válido).
2. Enviar los SMS reales multipart GSM-7 desde la SIM del teléfono (`SmsManager.sendMultipartTextMessage`) con pausa anti-bloqueo y confirmación real de red (`RESULT_OK`).
3. Generar automáticamente el PDF de evidencia estilo captura de pantalla **Android 16 / Google Mensajes** (con barra de estado, hora y batería reales del teléfono) — o adjuntar una **captura manual** desde galería.
4. Subir el PDF al servidor para guardarlo como **`ALERTA DE SMS DD-MM-YYYY-N.pdf`** dentro de la carpeta del oficio y del comprobante (`OFICIOS-DESCARGADOS` y `OFICIOS-TRABAJADOS`).

---

## 1. Configurar `.env` antes de compilar el APK

Edita el archivo `PROYECTO_WEB/APP/.env` (igual que un `.env` de Node.js):

```env
BACKEND_URL=https://sgdtools.soporgram.com
APP_API_KEY=pronabec_sms_app_2026_clave_segura
SMS_PAUSE_SECONDS=6
```

Al compilar con Gradle / Android Studio, `app/build.gradle.kts` lee automáticamente `.env` e inyecta esos valores en `BuildConfig`, de modo que el `.apk` ya nace preconfigurado con tu URL y API Key (y aún puedes cambiarlos o restaurarlos desde la pestaña `Config` en el teléfono).

---

## 2. Compilar el APK en Android Studio (en tu PC)

1. Abre **Android Studio** → **Open** → selecciona la carpeta:
   `C:\Users\Luis\Documents\Proyectos_python\ManejarMouseTeclado\PROYECTO_WEB\APP`
2. Espera a que **Gradle Sync** descargue las dependencias (usa Gradle `8.9`, JDK `17/21` y `compileSdk = 35` ya instalado en tu SDK).
3. Para generar el instalador `.apk`:
   - Menú **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   - El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.
4. Cópialo al teléfono Android (o instala directo por USB con `adb install app-debug.apk`).

---

## Configuración en el Teléfono (pestaña `Config`)

1. **URL del Servidor:** `https://sgdtools.soporgram.com` *(o `http://TU_IP_LOCAL:3000` en pruebas locales)*.
2. **API Key:** el valor de `APP_API_KEY` en `PROYECTO_WEB/BACKEND/.env` (`pronabec_sms_app_2026_clave_segura`).
3. Selecciona la **SIM institucional** y la **pausa entre SMS** (recomendado: `6` a `8` segundos).
4. Toca **Probar conexión** para confirmar `Conectado OK`.
