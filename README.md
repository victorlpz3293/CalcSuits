# CalcSuits

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84.svg)](https://developer.android.com/)
[![Min SDK](https://img.shields.io/badge/minSdk-24-informational.svg)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF.svg)](https://kotlinlang.org/)

**CalcSuits** es una suite matemática y técnica modular para Android construida con **Kotlin**, **Jetpack Compose** y **Material 3**.

---

## Módulos incluidos

- **Calculadora básica y científica:** Operaciones aritméticas encadenadas, memoria (`MC`, `MR`, `M+`, `M-`), historial persistente en Room y panel científico (`sin`, `cos`, `tan`, inversas, hiperbólicas, `log`, `ln`, `exp`, potencias, raíces, factoriales y constantes `π` y `e`).
  - **Precisión del motor:** Las cuatro operaciones aritméticas básicas (`+`, `-`, `*`, `/`), el módulo (`%`), los factoriales exactos (`0!` a `3248!` con `BigInteger`), el formateo en notación científica y el control de precisión decimal se calculan con `BigDecimal`. Las funciones trigonométricas, logaritmos, exponenciales, raíces y potencias no enteras se evalúan con `Double` (IEEE 754, ~15 dígitos significativos) y luego se convierten a `BigDecimal`.
- **Gráficas 2D:** Renderizado nativo en `Canvas` para funciones reales `f(x)` y ecuaciones contextuales del Solucionador con cuadrícula adaptable, trazado interactivo al tocar, zoom, paneo y manejo de discontinuidades.
- **Solucionador local y OCR matemático local opcional:** Evaluador paso a paso 100 % en dispositivo para expresiones matemáticas, porcentajes y ecuaciones lineales (`ax + b = c`) y cuadráticas (`ax² + bx + c = 0`), respaldado por un normalizador AST (`MathIrNormalizer`). Incluye **OCR matemático local opcional** (ONNX Runtime Android / TexTeller con descarga bajo demanda verificada por SHA-256) desde cámara y galería (Android Photo Picker), con corrección de orientación EXIF antes del preprocesado; no usa servicios de IA en la nube ni envía imágenes al exterior.
- **Conversores de unidades y monedas:**
  - **Unidades offline:** Longitud, masa, temperatura, área, volumen, velocidad, datos y tiempo.
  - **Monedas (USD, EUR, NIO, MXN, CRC, GBP):** Consulta tasas de cambio públicas sin clave API mediante **open.er-api.com** (ExchangeRate-API, con soporte nativo para córdoba nicaragüense `NIO` y atribución visible). Las tasas y su fecha/hora se almacenan en caché local con Jetpack DataStore: la app muestra primero la caché, intenta refrescar en segundo plano (con timeouts de red y botón manual de actualización) y conserva la caché sin interrumpir la interfaz si no hay conexión. Los montos se muestran con 2 decimales fijos y separador de miles.
- **Finanzas ampliadas:** Simulador de préstamos con sistemas de amortización **Francés** y **Alemán** (modo individual y comparativa lado a lado), periodicidad de pagos (mensual, quincenal —regla de calendario los días **15 y último día de cada mes**, respetando meses de 28/29/30/31 días sin deriva anual—, trimestral, semestral, anual), frecuencia de capitalización independiente, convención de tasa (**TNA** / **TEA**), prima/enganche opcional, selector de divisas (`NIO`, `USD`, `EUR`, `MXN`, `CRC`, `GBP`) y tabla de amortización completa; además de comparador de interés simple vs. compuesto y cálculo de IVA/impuestos (añadir o desglosar).
- **Ingeniería:** Ley de Ohm, potencia eléctrica, resistencias en serie/paralelo, divisor de voltaje y **Subnetting IPv4 avanzado** (análisis CIDR/máscara decimal sincronizado con red, broadcast, máscara, wildcard y rango de hosts, además de diseño de subredes **FLSM** y **VLSM**).
- **Programador:** Conversión simultánea entre **HEX**, **DEC**, **OCT** y **BIN** (8/16/32/64 bits), operaciones bit a bit (*bitwise*) y matriz interactiva de bits.
- **Ajustes:** Temas Sistema, Claro y Oscuro con opción de Negro puro (OLED), selector de idioma en la app (Sistema / Español / English), unidad angular (`DEG`/`RAD`), precisión decimal (2–12 dígitos), respuesta háptica, gestión del historial y sección *Acerca de* con licencias y código fuente.

---

## Especificaciones técnicas

- **Paquete / Application ID:** `com.calcsuits`
- **Min SDK:** `24` (Android 7.0)
- **Compile / Target SDK:** `36` (Android 16)
- **JVM Target:** Java `17`
- **Arquitectura:** Clean Architecture + MVVM + `StateFlow`
- **Stack principal:** Jetpack Compose, Material 3, Navigation Compose, Hilt (KSP), Room (con esquema versionado en `app/schemas/`), Jetpack DataStore, Retrofit + OkHttp + Gson, ONNX Runtime Android + AndroidX ExifInterface (OCR local opcional), Kotlin Coroutines & Flow
- **Pruebas automatizadas:** 178 pruebas unitarias (JUnit, Kotlin Coroutines Test y Robolectric)

---

## Estructura del proyecto

```text
CalcSuits/
├── .github/
│   ├── ISSUE_TEMPLATE/          # Plantillas de reporte de bugs y mejoras
│   └── workflows/               # CI con assembleDebug y testDebugUnitTest
├── app/
│   ├── schemas/                 # Esquemas JSON exportados de Room (v1+)
│   └── src/
│       ├── main/java/com/calcsuits/
│       │   ├── CalcSuitsApp.kt
│       │   ├── MainActivity.kt
│       │   ├── data/            # Room, DataStore, API open.er-api.com y caché de monedas
│       │   ├── di/              # Módulos Hilt y configuración de OkHttp/Retrofit
│       │   ├── domain/          # Modelos, casos de uso, MathExpressionEvaluator, préstamos y FLSM/VLSM
│       │   ├── features/
│       │   │   ├── ai/          # Solucionador local determinista, MathIrNormalizer y OCR local opcional
│       │   │   ├── converter/   # Conversores de unidades y divisas
│       │   │   ├── engineering/ # Ingeniería eléctrica y Subnetting IPv4 (FLSM/VLSM)
│       │   │   ├── finance/     # Finanzas ampliadas (Francés/Alemán, interés e impuestos)
│       │   │   ├── graph/       # Gráficas 2D y adaptador contextual
│       │   │   ├── programmer/  # Programador y matriz de bits
│       │   │   └── settings/    # Ajustes, preferencias y Acerca de
│       │   ├── model/           # Estado y acciones de la calculadora
│       │   ├── ui/              # Navegación, tema, componentes y pantallas base
│       │   └── viewmodel/       # CalculatorViewModel
│       └── test/java/com/calcsuits/ # 178 pruebas unitarias (JUnit + Coroutines Test + Robolectric)
├── licenses/
│   └── OFL-1.1.txt              # Texto completo de SIL OFL 1.1 (fuentes tipográficas)
├── CHANGELOG.md
├── CONTRIBUTING.md
├── LICENSE
├── PRIVACY.md
├── ROADMAP.md
└── THIRD_PARTY_NOTICES.md
```

---

## Compilación y pruebas

```bash
# Compilar APK de depuración (el debug.keystore del repositorio es opcional:
# si no existe, Android Gradle Plugin usa su firma de depuración por defecto)
./gradlew assembleDebug

# Ejecutar pruebas unitarias
./gradlew testDebugUnitTest

# Compilar APK de lanzamiento (con R8/ProGuard)
./gradlew assembleRelease
```

---

## Verificación para Google Play

Para cumplir con el requisito de alineación de páginas de **16 KB** en librerías nativas de 64 bits (`arm64-v8a` y `x86_64`) en Android 15+, el repositorio incluye el script `scripts/check_16kb_alignment.sh`:

```bash
bash scripts/check_16kb_alignment.sh app/build/outputs/bundle/release/app-release.aab
```

El flujo de CI **Release** (`.github/workflows/release.yml`) ejecuta automáticamente esta verificación tras compilar el AAB de lanzamiento y detiene el proceso si detecta alguna librería sin alinear.

---

## Documentación y cumplimiento

- **Hoja de ruta:** [ROADMAP.md](ROADMAP.md)
- **Historial de cambios:** [CHANGELOG.md](CHANGELOG.md)
- **Política de privacidad:** [PRIVACY.md](PRIVACY.md)
- **Avisos de terceros y fuentes:** [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)
- **Guía de contribución:** [CONTRIBUTING.md](CONTRIBUTING.md)

---

## Licencia y Autor

**CalcSuits — Suite matemática y técnica de precisión para Android**  
Copyright (C) 2026 Victor R. Lopez

Este programa es software libre: puedes redistribuirlo y/o modificarlo bajo los términos de la Licencia Pública General de GNU (GPL-3.0) publicada por la Free Software Foundation, ya sea la versión 3 de la Licencia o (a tu elección) cualquier versión posterior. Consulta el archivo [LICENSE](LICENSE) para más detalles.

**Autor:** Victor R. Lopez  
Web: [https://victorlpz3293.me](https://victorlpz3293.me)