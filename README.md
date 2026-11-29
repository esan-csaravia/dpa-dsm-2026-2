# ⚽ SportPro G3 — Plataforma Móvil de Gestión Deportiva Formativa

Plataforma móvil nativa desarrollada en **Android Jetpack Compose**, **Kotlin** y **Firebase Cloud Firestore**, potenciada con **IA Generativa (NVIDIA LLM)** para la gestión integral de academias de fútbol formativo.

---

## 🔑 Archivos de Configuración Obligatorios (¡Muy Importante!)

Para que la aplicación compile y funcione correctamente con la base de datos en vivo y la generación de crónicas con IA, debes asegurarte de colocar los siguientes **2 archivos clave**:

```
dpa-dsm-2026-2/
├── app/
│   └── google-services.json   <-- [1] Configuración de Firebase
├── nvidia.properties          <-- [2] Clave de API de NVIDIA AI
```

### 1. `google-services.json` (Conexión a Firebase)
- **Ubicación:** Copiar el archivo en la carpeta `app/google-services.json`.
- **Propósito:** Conecta la app a Firebase Authentication y Cloud Firestore.
- **Obtención:** Se descarga desde la consola de Firebase en la configuración de la app Android (`com.example.sportprog3`).

### 2. `nvidia.properties` (Crónicas Deportivas con IA)
- **Ubicación:** Crear o copiar el archivo en la **raíz del proyecto** (`/nvidia.properties`).
- **Contenido del archivo:**
  ```properties
  NVIDIA_API_KEY=nvapi-tu_api_key_aqui
  NVIDIA_MODEL=nvidia/nemotron-3.5-lightning-30b-a3b
  ```
- **Propósito:** Habilita el módulo de **Crónica con IA (US-016)** para sintetizar resúmenes narrativos de partidos finalizados sin enviar datos personales sensibles.

---

## 🚀 Requisitos y Pasos para Ejecutar

### Requisitos Previos
- **Android Studio** Ladybug (2024.2.1) o superior.
- **JDK 17** o Java 11.
- Dispositivo físico o Emulador Android con **Android 14 (API 34)** o superior.

### Pasos de Instalación y Ejecución

1. **Clonar o abrir el proyecto** en Android Studio.
2. **Colocar los archivos obligatorios:** `app/google-services.json` y `nvidia.properties`.
3. **Sincronizar Gradle:** Haz clic en `Sync Project with Gradle Files`.
4. **Compilar y Ejecutar:**
   - Desde terminal: `./gradlew :app:assembleDebug`
   - O presiona **Run** (`Shift + F10`) desde Android Studio.

---

## 👥 Cuentas de Prueba Ejemplo (Datos Ficticios)

| Rol | Correo Ficticio de Ejemplo | Contraseña Ejemplo | Capacidades Principales |
|---|---|---|---|
| 👑 **Administrador** | `admin.demo@sportpro.pe` | `K9#mX2$pL7` | Gestión de categorías, programación de partidos, aprobación de entrenadores, vínculo de apoderados y mensualidades. |
| 📋 **Entrenador** | `entrenador.demo@sportpro.pe` | `T4!vR9#qZ1` | Operador de partido en vivo, marcador, eventos cronológicos, asistencia a entrenamientos y generación de crónica con IA. |
| 🏃 **Jugador** | `jugador.demo@sportpro.pe` | `W8$kP3!bN5` | Ficha deportiva, consulta de convocatorias, confirmación de disponibilidad a partidos y estadísticas acumuladas. |
| 👨‍👩‍👧 **Padre de Familia** | `padre.demo@sportpro.pe` | `F6#jL1$tY4` | Panel familiar, seguimiento deportivo de hijos vinculados, respuesta a citaciones y pagos de mensualidades. |

---

## ✨ Funcionalidades Principales

- ⏱️ **Operador de Partido en Vivo (US-012/013/014):** Control de reloj, fases del partido (1PT, Entretiempo, 2PT), marcador en tiempo real y registro cronológico de eventos.
- 🤖 **Crónica Narrativa con IA (US-016):** Generación automática de resúmenes deportivos concisos usando los modelos Nemotron de NVIDIA Nim.
- 📋 **Convocatorias y Alineaciones (US-010/036):** Citación de jugadores, confirmación de disponibilidad por apoderados y preparación de alineación inicial (titulares y suplentes).
- 🏆 **Plantel e Incorporación de Jugadores (US-005/040):** Gestión de dorsales, posiciones, fichas médicas/deportivas e incorporación con regla de asignación única por equipo.
- 👨‍👩‍👧 **Aprobación de Entrenadores y Vínculos (US-028/025):** Aprobación administrativa de cuentas técnicas y vinculación entre padres e hijos.
- 📊 **Estadísticas Acumuladas (US-015):** Tablas automáticas de goleadores, asistidores, disciplina y rendimiento del equipo.
- 💳 **Mensualidades Simuladas (US-007):** Control de estados de pago (*Al día, Pendiente, Vencida*) por nombre completo del deportista.
- 📢 **Comunidad y Moderación (US-017/019):** Muro social de publicaciones, comentarios en tiempo real y centro de moderación de contenidos.

---

## 🛠️ Tecnologías Utilizadas

- **Lenguaje:** Kotlin 2.x
- **UI Framework:** Jetpack Compose (Material3)
- **Base de Datos & Backend:** Firebase Cloud Firestore & Authentication
- **Integración IA:** NVIDIA Nim Cloud APIs (Nemotron 3.5)
- **Construcción:** Gradle 9.x con AGP (Android Gradle Plugin)
