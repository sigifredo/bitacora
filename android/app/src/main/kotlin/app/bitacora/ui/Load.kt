package app.bitacora.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.bitacora.Entry
import kotlinx.coroutines.CancellationException

class Loaded<T>(val data: T?, val error: String?, val loading: Boolean)

/**
 * Pide datos al entrar y cada vez que cambia una de las `keys` (la respuesta de una petición anterior se descarta). Mientras
 * carga se conserva lo anterior, que además queda en la pantalla (`entry`) para no perder la posición al volver a ella.
 */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T : Any> rememberLoad(entry: Entry, name: String, vararg keys: Any?, block: suspend () -> T): Loaded<T> {
    var state by remember(name) { mutableStateOf(Loaded(entry.cache[name] as T?, null, true)) }
    LaunchedEffect(name, *keys) {
        state = Loaded(state.data, null, true)
        state = try {
            val data = block()
            entry.cache[name] = data
            Loaded(data, null, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Loaded(null, e.message ?: "Error inesperado", false)
        }
    }
    return state
}
