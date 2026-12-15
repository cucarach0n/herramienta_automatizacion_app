# SGDTOOLS APP — App Android SMS Notificador (`PROYECTO_WEB/APP`)

Aplicación nativa Android (**Kotlin + Jetpack Compose**) conectada al Backend NestJS (`https://sgdtools.soporgram.com`) con autenticación por usuario (`username` + contraseña vía JWT Bearer + Refresh Token cifrado en Android Keystore) para:
1. Iniciar sesión con tu cuenta institucional (`username` y contraseña) y cambiar tu contraseña directamente desde la App.
2. Descargar la cola SMS de tus Marcos de Trabajo / Lotes Excel propios — y consultar los lotes de otros operadores en **modo solo lectura**.
3. Enviar los SMS reales multipart GSM-7 desde la SIM del teléfono (`SmsManager.sendMultipartTextMessage`) con pausa anti-bloqueo y refresco automático de sesión en lotes largos.
4. Generar automáticamente el PDF de evidencia estilo captura de pantalla **Android 16 / Google Mensajes** — o adjuntar una **captura manual** desde galería — y subirlo al servidor.

---

## 1. Configurar `.env` antes de compilar el APK

Edita el archivo `PROYECTO_WEB/APP/.env`:

```env
BACKEND_URL=https://sgdtools.soporgram.com
SMS_PAUSE_SECONDS=6
```

Al compilar con Gradle / Android Studio, `app/build.gradle.kts` lee automáticamente `.env` e inyecta esos valores en `BuildConfig`. Ya no se requiere `APP_API_KEY` (la autenticación es 100% por usuario con JWT).

---

## 2. Compilar el APK en Android Studio (en tu PC)

1. Abre **Android Studio** → **Open** → selecciona la carpeta:
   `C:\Users\Luis\Documents\Proyectos_python\ManejarMouseTeclado\PROYECTO_WEB\APP`
2. Espera a que **Gradle Sync** termine.
3. Menú **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.
5. Cópialo al teléfono Android (o instala directo por USB con `adb install app-debug.apk`).

---

## 3. Primer acceso en el teléfono

1. Abre **SGDTOOLS APP**.
2. Inicia sesión con tu **username** y **contraseña** (los mismos de la plataforma web).
3. Si necesitas apuntar a un servidor local para pruebas, toca **Configurar servidor** en la pantalla de Login.
4. Selecciona tu **SIM** y la **pausa entre SMS** en la pestaña `Config`.
