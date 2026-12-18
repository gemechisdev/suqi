package et.suqi.app.data.backend

import et.suqi.app.data.api.SuqiApiService
import et.suqi.app.data.local.SuqiDatabase

/** staging and prod: there is no embedded backend, so R8 can remove it and its demo data. */
object BuiltinBackendFactory {
    fun create(db: SuqiDatabase): SuqiApiService = error("The builtin backend exists only in the dev flavor")
}
