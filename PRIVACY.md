[Español](#es) | [English](#en)

---

<a id="es"></a>
# Política de Privacidad — CalcSuits

**Última actualización:** diciembre de 2026

En **CalcSuits** respetamos tu privacidad. Esta política explica de forma clara qué datos maneja la aplicación y cómo utiliza el acceso a Internet.

---

## 1. Datos que recopilamos

**CalcSuits no recopila, transmite ni almacena datos personales en servidores propios ni de terceros.**

En particular, la aplicación:
- No solicita registro, inicio de sesión, correo electrónico ni datos de identificación.
- No integra SDKs de analítica, seguimiento (*tracking*), telemetría ni redes de publicidad.
- No recopila ubicación, contactos, fotos, archivos ni identificadores publicitarios del dispositivo.

---

## 2. Almacenamiento local en tu dispositivo

Toda la información generada mientras usas CalcSuits permanece exclusivamente en tu dispositivo:
- **Historial de cálculos:** guardado localmente mediante Room (SQLite).
- **Preferencias de usuario** (tema, idioma, precisión decimal, unidad angular, vibración): guardadas localmente mediante Jetpack DataStore.
- **Caché de tasas de cambio:** las últimas tasas consultadas y su fecha de actualización se almacenan localmente en DataStore para permitir el uso sin conexión.
- **Modelo OCR local (opcional, bajo demanda):** si decides activar el escaneo de fórmulas dentro del Solucionador, los archivos del modelo `TexTeller3-ONNX` (~195 MB) se guardan en el almacenamiento privado de la app (`filesDir/ocr_models/`) tras verificar su integridad SHA-256. Todas las inferencias OCR se ejecutan 100% offline en tu dispositivo. Las fotos capturadas temporalmente en `cacheDir/ocr_tmp/` se eliminan automáticamente al finalizar, cancelar o reiniciar la app.

La copia de seguridad automática de Android en la nube está desactivada (`android:allowBackup="false"`). Puedes eliminar tu historial en cualquier momento desde **Ajustes → Limpiar historial de cálculos**, o borrar todos los datos locales (incluido el modelo OCR si lo descargaste) desinstalando la aplicación o limpiando su almacenamiento en los ajustes del sistema.

---

## 3. Acceso a Internet (usos estrictamente limitados)

CalcSuits declara el permiso `android.permission.INTERNET` y lo utiliza **únicamente** en dos casos opcionales:

1. **Tasas de cambio (sección Moneda):** al consultar o actualizar divisas desde **ExchangeRate-API** (`https://open.er-api.com`) por HTTPS.
2. **Descarga única bajo demanda del modelo OCR local (sección Solucionador):** solo si pulsas descargar el modelo `TexTeller3-ONNX` desde Hugging Face (`https://huggingface.co/onnx-community/TexTeller3-ONNX`) por HTTPS con verificación estricta SHA-256. Una vez descargado, el reconocimiento OCR funciona completamente sin conexión.

- CalcSuits **nunca** envía tus imágenes, fotografías, fórmulas matemáticas ni datos personales a servidores propios ni de terceros.
- Como en cualquier solicitud HTTPS estándar en Internet, el proveedor del servicio puede recibir metadatos técnicos básicos de conexión (como tu dirección IP) sujetos a sus políticas ([ExchangeRate-API](https://www.exchangerate-api.com), [Hugging Face](https://huggingface.co/privacy)).
- Si prefieres usar la app sin Internet, la calculadora, el solucionador determinista, el graficador 2D contextual y el OCR (una vez descargado el modelo) funcionan 100% sin conexión.

---

## 4. Permisos del dispositivo

- **`android.permission.CAMERA` (opcional y bajo demanda):** se solicita únicamente cuando pulsas el botón de cámara dentro del **Solucionador** para fotografiar una fórmula matemática. Si lo deniegas, puedes seguir usando la app normalmente o seleccionar imágenes con el **Android Photo Picker** del sistema (que no requiere permisos de almacenamiento).
- **Sin permisos amplios de almacenamiento:** CalcSuits nunca solicita `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES` ni `READ_MEDIA_VIDEO`. Tampoco accede a micrófono, ubicación ni contactos.

---

## 5. Privacidad de menores

CalcSuits es una calculadora de uso general y no está dirigida específicamente a niños. La aplicación no recopila datos personales de ningún usuario, incluidos los menores de edad.

---

## 6. Cambios a esta política

Si en futuras versiones se incorporan funciones opcionales que impliquen nuevos permisos o servicios de red, esta política se actualizará antes de su publicación indicando la nueva fecha de vigencia.

---

## 7. Contacto

Si tienes preguntas sobre esta Política de Privacidad o sobre el tratamiento de datos en CalcSuits, puedes escribir a **vlopez@victorlpz3293.me**, abrir un *issue* en el repositorio oficial del proyecto o consultar la documentación en [README.md](README.md).

---

<a id="en"></a>
# Privacy Policy — CalcSuits

**Last updated:** December 2026

At **CalcSuits**, we respect your privacy. This policy clearly explains what data the application handles and how it uses Internet access.

---

## 1. Data We Collect

**CalcSuits does not collect, transmit, or store personal data on our own servers or on third-party servers.**

In particular, the application:
- Does not request registration, sign-in, email addresses, or identifying information.
- Does not integrate analytics, tracking, telemetry, or advertising network SDKs.
- Does not collect location, contacts, photos, files, or device advertising identifiers.

---

## 2. Local Storage on Your Device

All information generated while you use CalcSuits remains exclusively on your device:
- **Calculation history:** stored locally using Room (SQLite).
- **User preferences** (theme, language, decimal precision, angle unit, haptic feedback): stored locally using Jetpack DataStore.
- **Exchange rate cache:** the most recently fetched rates and their update timestamp are stored locally in DataStore to allow offline use.
- **Local OCR model (optional, on demand):** if you choose to enable formula scanning inside the Solver, the `TexTeller3-ONNX` model files (~195 MB) are saved in the app's private storage (`filesDir/ocr_models/`) after verifying their SHA-256 integrity. All OCR inferences run 100% offline on your device. Photos temporarily captured in `cacheDir/ocr_tmp/` are automatically deleted upon completion, cancellation, or app restart.

Android automatic cloud backup is disabled (`android:allowBackup="false"`). You can delete your history at any time from **Settings → Clear calculation history**, or erase all local data (including the OCR model if you downloaded it) by uninstalling the application or clearing its storage in system settings.

---

## 3. Internet Access (Strictly Limited Uses)

CalcSuits declares the `android.permission.INTERNET` permission and uses it **only** in two optional cases:

1. **Exchange rates (Currency section):** when fetching or updating currencies from **ExchangeRate-API** (`https://open.er-api.com`) over HTTPS.
2. **One-time on-demand download of the local OCR model (Solver section):** only if you tap to download the `TexTeller3-ONNX` model from Hugging Face (`https://huggingface.co/onnx-community/TexTeller3-ONNX`) over HTTPS with strict SHA-256 verification. Once downloaded, OCR recognition works completely offline.

- CalcSuits **never** sends your images, photographs, mathematical formulas, or personal data to our own servers or to third-party servers.
- As with any standard HTTPS request on the Internet, the service provider may receive basic technical connection metadata (such as your IP address) subject to their policies ([ExchangeRate-API](https://www.exchangerate-api.com), [Hugging Face](https://huggingface.co/privacy)).
- If you prefer to use the app without Internet access, the calculator, deterministic solver, contextual 2D grapher, and OCR (once the model is downloaded) work 100% offline.

---

## 4. Device Permissions

- **`android.permission.CAMERA` (optional and on demand):** requested only when you tap the camera button inside the **Solver** to photograph a mathematical formula. If you deny it, you can continue using the app normally or select images using the system **Android Photo Picker** (which requires no storage permissions).
- **No broad storage permissions:** CalcSuits never requests `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, or `READ_MEDIA_VIDEO`. It also never accesses the microphone, location, or contacts.

---

## 5. Children's Privacy

CalcSuits is a general-purpose calculator and is not specifically directed at children. The app does not collect personal data from any user, including minors.

---

## 6. Changes to This Policy

If future versions introduce optional features that require new permissions or network services, this policy will be updated prior to release indicating the new effective date.

---

## 7. Contact

If you have questions about this Privacy Policy or about data handling in CalcSuits, you can write to **vlopez@victorlpz3293.me**, open an issue in the official project repository or consult the documentation in [README.md](README.md).
