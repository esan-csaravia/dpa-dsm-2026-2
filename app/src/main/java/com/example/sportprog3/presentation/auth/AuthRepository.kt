package com.example.sportprog3.presentation.auth

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.example.sportprog3.data.remote.FirebaseMatchManager
import com.example.sportprog3.data.remote.CoachAssignments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed class RegisterResult {
    object Success : RegisterResult()
    data class DuplicateEmail(val message: String) : RegisterResult()
    data class Error(val message: String) : RegisterResult()
}

sealed class LoginResult {
    data class Success(val uid: String, val role: String, val name: String, val mode: SessionMode) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

sealed class PasswordResetResult {
    object Success : PasswordResetResult()
    data class Error(val message: String) : PasswordResetResult()
}

object AuthRepository {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun registerUser(
        nombre: String,
        apellidos: String,
        email: String,
        password: String,
        role: String
    ): RegisterResult {
        var accountCreated = false
        return try {
            val authResult = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            accountCreated = true
            val uid = authResult.user?.uid ?: throw Exception("No se pudo obtener el identificador de usuario.")

            val estadoRol = when (role) {
                "Jugador", "Padre de familia" -> "aprobado"
                "Entrenador", "Administrador" -> "pendiente"
                else -> "pendiente"
            }

            val userMap = hashMapOf(
                "uid" to uid,
                "nombre" to nombre.trim(),
                "apellidos" to apellidos.trim(),
                "email" to email.trim(),
                "rol" to role,
                "estadoRol" to estadoRol,
                "academiaId" to FirebaseMatchManager.DEMO_ACADEMY_ID
            )

            firestore.collection("usuarios").document(uid).set(userMap).await()

            // Create initial active account status in accesos/{uid}
            val accesoMap = hashMapOf("estadoCuenta" to "ACTIVA")
            firestore.collection("accesos").document(uid).set(accesoMap).await()

            if (role == "Jugador") {
                val demoAcademy = FirebaseMatchManager.DEMO_ACADEMY_ID
                val dirMap = hashMapOf(
                    "nombreDeportivo" to "$nombre $apellidos".trim()
                )
                firestore.collection("academias").document(demoAcademy)
                    .collection("directorioJugadoresDemo").document(uid).set(dirMap).await()
            }

            if (role == "Entrenador" || role == "Administrador") {
                val demoAcademy = FirebaseMatchManager.DEMO_ACADEMY_ID
                val miembroMap = hashMapOf(
                    "rol" to role,
                    "estadoRol" to "PENDIENTE",
                    "activo" to false,
                    "equipoIds" to emptyList<String>()
                )
                firestore.collection("academias").document(demoAcademy)
                    .collection("miembros").document(uid).set(miembroMap).await()

                if (role == "Entrenador") {
                    val dirMap = hashMapOf(
                        "nombre" to nombre.trim(),
                        "apellidos" to apellidos.trim()
                    )
                    firestore.collection("academias").document(demoAcademy)
                        .collection("directorioEntrenadores").document(uid).set(dirMap).await()
                }
            }

            RegisterResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseNetworkException) {
            if (accountCreated) {
                RegisterResult.Error("La cuenta se creó, pero no se pudo confirmar su perfil. Contacta al administrador antes de volver a registrarte.")
            } else {
                RegisterResult.Error("Error de red: No hay conexión con Firebase. Revisa el acceso a Internet de tu dispositivo o emulador.")
            }
        } catch (e: FirebaseAuthUserCollisionException) {
            RegisterResult.DuplicateEmail("Ya existe una cuenta registrada con este correo. Puedes iniciar sesión.")
        } catch (e: FirebaseAuthWeakPasswordException) {
            RegisterResult.Error("La contraseña es muy débil. Intenta con una contraseña más segura.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            RegisterResult.Error("El formato del correo o credenciales no es válido.")
        } catch (e: Exception) {
            if (accountCreated) {
                Log.e("AuthRepository", "La cuenta se creó, pero no se pudo confirmar el perfil", e)
                return RegisterResult.Error("La cuenta se creó, pero no se pudo confirmar su perfil. Contacta al administrador antes de volver a registrarte.")
            }
            val msg = e.localizedMessage ?: ""
            if (msg.contains("email-already-in-use", ignoreCase = true) || msg.contains("already in use", ignoreCase = true)) {
                RegisterResult.DuplicateEmail("Ya existe una cuenta registrada con este correo. Puedes iniciar sesión.")
            } else if (msg.contains("network error", ignoreCase = true) ||
                msg.contains("unreachable host", ignoreCase = true) ||
                msg.contains("RecaptchaAction", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true)
            ) {
                RegisterResult.Error("Error de red: No se pudo conectar a Firebase. Verifica la conexión a Internet de tu emulador o dispositivo.")
            } else {
                RegisterResult.Error("Error al registrar: ${e.localizedMessage ?: "Ocurrió un error inesperado."}")
            }
        } finally {
            if (accountCreated) auth.signOut()
        }
    }

    suspend fun loginUser(
        email: String,
        password: String
    ): LoginResult {
        var authenticated = false
        return try {
            val authResult = auth.signInWithEmailAndPassword(email.trim(), password).await()
            authenticated = true
            val uid = authResult.user?.uid ?: throw Exception("No se pudo obtener el identificador de usuario.")

            val docSnapshot = firestore.collection("usuarios").document(uid).get(Source.SERVER).await()

            if (docSnapshot.exists()) {
                val role = docSnapshot.getString("rol")
                if (role.isNullOrBlank()) {
                    auth.signOut()
                    return LoginResult.Error("Tu perfil no tiene un rol válido. Contacta al administrador.")
                }
                val nombre = docSnapshot.getString("nombre") ?: ""
                val apellidos = docSnapshot.getString("apellidos") ?: ""
                val fullName = if (nombre.isNotEmpty()) "$nombre $apellidos".trim() else "Usuario"

                val account = firestore.collection("accesos").document(uid).get(Source.SERVER).await()
                var accountState = if (account.exists()) {
                    account.getString("estadoCuenta")
                } else null

                // Ensure Jugador or Padre accounts default to ACTIVA
                if (accountState == null && role in setOf("Jugador", "Padre de familia", "Padre/Apoderado", "Padre", "Apoderado")) {
                    accountState = "ACTIVA"
                    try {
                        firestore.collection("accesos").document(uid).set(mapOf("estadoCuenta" to "ACTIVA")).await()
                    } catch (_: Exception) {}
                }

                if (accountState == null) {
                    accountState = "PENDIENTE"
                }

                val staff = role == "Administrador" || role == "Entrenador"
                val profileAcademy = docSnapshot.getString("academiaId").orEmpty().trim()
                val approved = if (staff && accountState == "ACTIVA") {
                    val memberAcademy = profileAcademy.ifEmpty {
                        if (role == "Administrador") FirebaseMatchManager.DEMO_ACADEMY_ID else ""
                    }
                    val member = memberAcademy.takeIf { it.isNotEmpty() }?.let {
                        firestore.collection("academias").document(it)
                            .collection("miembros").document(uid).get(Source.SERVER).await()
                    }
                    val approvedMember = member != null && member.exists() && member.getBoolean("activo") == true &&
                        member.getString("estadoRol") == "APROBADO" && member.getString("rol") == role
                    if (approvedMember && role == "Entrenador") {
                        try {
                            firestore.collection("academias").document(memberAcademy)
                                .collection("directorioEntrenadores").document(uid)
                                .set(mapOf("nombre" to nombre, "apellidos" to apellidos)).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            throw IllegalStateException(
                                "No se pudo actualizar tu nombre en el directorio de entrenadores. Inténtalo nuevamente.",
                                e
                            )
                        }
                    }
                    if (approvedMember || role != "Entrenador") approvedMember else {
                        val assignments = firestore.collectionGroup("asignacionesEntrenador")
                            .whereEqualTo("entrenadorUid", uid).get(Source.SERVER).await().documents.mapNotNull {
                                CoachAssignments.parse(it.reference.path, uid,
                                    it.getString("entrenadorUid"), it.getString("estado"))
                            }
                        val academy = CoachAssignments.resolveAcademy(profileAcademy, assignments)
                        academy != null && assignments.any { it.academyId == academy }
                    }
                } else if (!staff) {
                    true
                } else false

                val mode = SessionPolicy.resolve(role, accountState, approved)
                LoginResult.Success(uid = uid, role = role, name = fullName, mode = mode)
            } else {
                auth.signOut()
                LoginResult.Error("No se encontró tu perfil. Contacta al administrador.")
            }
        } catch (e: CancellationException) {
            if (authenticated) auth.signOut()
            throw e
        } catch (_: FirebaseNetworkException) {
            if (authenticated) auth.signOut()
            LoginResult.Error("Error de red: No hay conexión con Firebase. Revisa el acceso a Internet de tu dispositivo o emulador.")
        } catch (e: IllegalStateException) {
            if (authenticated) auth.signOut()
            LoginResult.Error(e.message ?: "No se pudo validar tu cuenta.")
        } catch (e: IllegalArgumentException) {
            if (authenticated) auth.signOut()
            LoginResult.Error(e.message ?: "No se pudo validar tu perfil.")
        } catch (e: Exception) {
            if (authenticated) auth.signOut()
            val msg = e.localizedMessage ?: ""
            val userFriendlyMsg = when {
                msg.contains("network error", ignoreCase = true) ||
                msg.contains("unreachable host", ignoreCase = true) ||
                msg.contains("RecaptchaAction", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ->
                    "Error de conexión: No se pudo conectar a Firebase. Revisa el acceso a Internet de tu emulador o dispositivo."
                msg.contains("user-not-found", ignoreCase = true) || msg.contains("no user record", ignoreCase = true) ->
                    "No existe una cuenta registrada con este correo."
                msg.contains("wrong-password", ignoreCase = true) || msg.contains("invalid-credential", ignoreCase = true) ->
                    "Correo o contraseña incorrectos."
                else -> "Error de inicio de sesión: ${e.localizedMessage ?: "Credenciales inválidas."}"
            }
            LoginResult.Error(userFriendlyMsg)
        }
    }

    suspend fun sendPasswordReset(email: String): PasswordResetResult = try {
        auth.sendPasswordResetEmail(email.trim()).await()
        PasswordResetResult.Success
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseNetworkException) {
        PasswordResetResult.Error("No hay conexión con Firebase. Revisa tu conexión a Internet.")
    } catch (e: Exception) {
        Log.w("AuthRepository", "No se pudo solicitar la recuperación de contraseña", e)
        PasswordResetResult.Error("No se pudo solicitar la recuperación. Inténtalo nuevamente.")
    }

    fun logout() {
        try {
            auth.signOut()
        } catch (_: Exception) {}
    }
}
