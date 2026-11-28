package com.example.sportprog3.presentation.match

import com.google.firebase.firestore.FirebaseFirestoreException

const val COACH_ONLY_NOTICE =
    "Solo el Entrenador asignado y aprobado para este equipo puede iniciar, controlar, registrar eventos " +
        "o reiniciar el partido. El Administrador programa y consulta, pero no lo opera."

internal fun isMatchError(message: String): Boolean {
    val normalized = message.lowercase()
    return normalized.contains("error") ||
        normalized.contains("denegado") ||
        normalized.contains("no tienes permiso") ||
        normalized.contains("no existe") ||
        normalized.contains("invalido") ||
        normalized.contains("fallo") ||
        normalized.contains("bloqueado") ||
        normalized.contains("revis") ||
        normalized.contains("permission") ||
        normalized.contains("insufficient")
}

internal fun matchActionError(action: String, error: Throwable?, hint: String = ""): String {
    if (error == null) return "No se pudo $action. Inténtalo nuevamente."
    var cause: Throwable? = error
    while (cause != null) {
        if (cause is FirebaseFirestoreException) {
            when (cause.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    return "Permiso denegado al $action. Solo el Entrenador asignado y aprobado para este " +
                        "equipo puede realizar acciones operativas en vivo. " +
                        "Verifica que tu cuenta tenga el rol de Entrenador activo y asignado a este equipo." +
                        if (hint.isBlank()) "" else " $hint"
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    return "Error de conexión al $action. Sin acceso a Firestore. Revisa tu conexión a Internet."
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    return "Acción no permitida al $action. El partido no está en el estado o alineación requerida. " +
                        if (hint.isBlank()) "Confirma antes la alineación inicial en US-036." else hint
                else -> {}
            }
        }
        val msg = cause.message.orEmpty().lowercase()
        if (msg.contains("permission_denied") || msg.contains("permission-denied") || msg.contains("permission denied") || msg.contains("insufficient permissions")) {
            return "Permiso denegado al $action. Solo el Entrenador asignado y aprobado para este equipo puede realizar esta operación en vivo. " +
                if (hint.isBlank()) "Verifica tu rol de Entrenador." else hint
        }
        if (msg.contains("network error") || msg.contains("unavailable") || msg.contains("timeout")) {
            return "Error de conexión al $action. Revisa la conexión a Internet de tu emulador o dispositivo."
        }
        cause = cause.cause
    }
    return "No se pudo $action: ${error.localizedMessage ?: "Ocurrió un error en Firestore."}" +
        if (hint.isBlank()) "" else " $hint"
}
