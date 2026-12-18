package et.suqi.app

import com.google.firebase.messaging.FirebaseMessagingService
import et.suqi.app.data.repository.SuqiRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Notification messages are shown by the system; only token rotation needs code. */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        CoroutineScope(Dispatchers.IO).launch {
            SuqiRepository.getInstance(applicationContext).registerPushToken(token)
        }
    }
}
