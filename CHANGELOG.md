# Changelog

Todos los cambios notables en **CalcSuits** se documentan en este archivo.

El formato está basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y este proyecto sigue [Versionado Semántico](https://semver.org/lang/es/).

---

## [Unreleased]

---

## [1.0.0] - 2026-12-30

### Añadido
- **OCR matemático local opcional (ONNX Runtime Android / TexTeller):** Escaneo de expresiones desde cámara y galería (Android Photo Picker) exclusivamente dentro del Solucionador, con descarga opcional bajo demanda verificada por SHA-256, inferencia 100 % en dispositivo con KV-cache (sin API keys ni envío de imágenes), normalizador AST (`MathIrNormalizer`) con soporte de subíndices y separación de macros visuales/semánticas, y corrección de orientación EXIF (`androidx.exifinterface`) antes del preprocesado.
- **Finanzas ampliadas:** Simulador de préstamos con sistemas de amortización **Francés** y **Alemán** (modo individual y comparativo lado a lado), periodicidad de pagos (mensual, quincenal, trimestral, semestral y anual), frecuencia de capitalización independiente, convención de tasa (**TNA** vs. **TEA**), prima/enganche opcional y selector de divisas (`NIO`, `USD`, `EUR`, `MXN`, `CRC`, `GBP`).
- **Ingeniería — Subnetting IPv4 (FLSM y VLSM):** Análisis IPv4 con entrada sincronizada de prefijo CIDR y máscara decimal, y herramienta de diseño de subredes **FLSM** (por cantidad de subredes o hosts requeridos) y **VLSM** (asignación de máscara variable por lista de requerimientos).
- **Esquema Room versionado:** `exportSchema = true` en `CalculatorDatabase` con `room.schemaLocation` configurado vía KSP y exportación del esquema v1 en `app/schemas/`.
- **Calculadora básica y científica:** Operaciones aritméticas con `BigDecimal`, funciones científicas (`sin`, `cos`, `tan`, inversas, hiperbólicas, `log`, `ln`, `exp`, raíz, factorial y potencias), memoria (`MC`, `MR`, `M+`, `M-`) e historial persistente en Room.
- **Gráficas 2D:** Renderizado nativo en `Canvas` con cuadrícula adaptable, trazado interactivo al tocar, zoom, paneo y detección de discontinuidades.
- **Solucionador local determinista:** Resolución paso a paso en dispositivo de expresiones aritméticas, porcentajes y ecuaciones lineales y cuadráticas (sin IA ni envío de datos externos).
- **Conversores de unidades y monedas:**
  - 8 categorías offline (longitud, masa, temperatura, área, volumen, velocidad, datos y tiempo).
  - Módulo de monedas (USD, EUR, NIO, MXN, CRC, GBP) conectado a **open.er-api.com** sin clave API, con caché local + fecha/hora en Jetpack DataStore, refresco en segundo plano con timeouts de OkHttp, respaldo offline sin interrumpir la UI, atribución visible a ExchangeRate-API y formato fijo de 2 decimales con separador de miles.
- **Finanzas:** Simulador de préstamos con tabla de amortización, comparador de interés simple vs. compuesto y cálculo de IVA/impuestos.
- **Ingeniería:** Ley de Ohm, potencia eléctrica, resistencias en serie/paralelo, divisor de voltaje y Subnetting IPv4.
- **Programador:** Conversión simultánea entre HEX, DEC, OCT y BIN (8/16/32/64 bits), operaciones bit a bit y matriz interactiva de bits.
- **Ajustes y personalización:**
  - Selector de tema (Sistema, Claro, Oscuro) e interruptor independiente de Negro puro (OLED).
  - Internacionalización completa en Español e Inglés con selector de idioma dentro de la app (`AppCompatDelegate.setApplicationLocales` + `localeConfig`).
  - Precisión decimal configurable (2–12 dígitos), unidad angular (`DEG`/`RAD`), respuesta háptica y borrado de historial.
  - Sección *Acerca de* con aviso de ausencia de garantía GPL-3.0, visor de licencia GPL-3.0, licencias de terceros y enlace al código fuente.
- **Ergonomía de scroll:** Patrón compartido `CalcPinnedScaffold` que mantiene fijos los encabezados de contexto y desplaza únicamente el contenido secundario.
- **Compilación, pruebas y cumplimiento:** `compileSdk`/`targetSdk` 36, reglas R8/ProGuard (`proguard-rules.pro`), 71 pruebas unitarias (JUnit + Coroutines Test), flujo CI en GitHub Actions, `PRIVACY.md`, `THIRD_PARTY_NOTICES.md` y texto completo de SIL OFL 1.1 (`licenses/OFL-1.1.txt`).
- **Configuración de release firmado (AAB):** Firma `release` condicional en `app/build.gradle.kts` activada solo mediante variables de entorno (`SIGNING_KEYSTORE_*`), `versionName` unificado en `"1.0.0"` (`versionCode = 1`), workflow `.github/workflows/release.yml` (disparado manualmente o por tags `v*`) con verificación de alineación de páginas de 16 KB (`scripts/check_16kb_alignment.sh`), verificación `jarsigner`, huella SHA-256, subida de `.aab` y `mapping.txt` como artefactos (30 días) y limpieza garantizada del keystore temporal.

### Corregido
- **Precedencia del menos unario (`MathExpressionEvaluator`):** El operador unario `u-` ahora tiene menor precedencia que `^` y mayor que `*` y `/`, cumpliendo la convención matemática (`-2^2 = -4`, `-x^2 = -9` en `x = 3`, `(-2)^2 = 4`, `2^-2 = 0.25`, `-2^2*3 = -12`, `2*-3^2 = -18` y `-2! = -2`).
- **Orientación EXIF en OCR (`OcrImageDecoder`):** Lectura y aplicación automática de rotaciones y volteos EXIF antes de la conversión a escala de grises tanto para capturas de cámara como para imágenes de galería.

### Pruebas
- Suite ampliada a **202 pruebas unitarias** (JUnit, Kotlin Coroutines Test y Robolectric) cubriendo evaluador matemático, factorial exacto con `BigInteger`, normalizador AST, OCR/EXIF, gráficas 2D, finanzas ampliadas, FLSM/VLSM, conversores, programador, navegación, ajustes y persistencia.
