package et.suqi.app.data.backend

import et.suqi.app.data.api.SuqiApiService
import et.suqi.app.data.local.SuqiDatabase

/** dev flavor only: the embedded SQLite backend. */
object BuiltinBackendFactory {
    fun create(db: SuqiDatabase): SuqiApiService = BuiltinSqliteBackend(db)
}
