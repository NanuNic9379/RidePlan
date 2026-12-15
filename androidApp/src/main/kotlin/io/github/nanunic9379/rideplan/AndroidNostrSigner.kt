package io.github.nanunic9379.rideplan

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.nanunic9379.rideplan.social.Nip19
import io.github.nanunic9379.rideplan.social.NostrSigner
import io.github.nanunic9379.rideplan.social.SignerInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The key of the rider stays in a signer app such as Amber (NIP-55, #3): RidePlan asks it
 * for the public key and for each signature through intents, and never sees the private key.
 *
 * Create it while the activity is being created: the result launcher must be registered then.
 */
class AndroidNostrSigner(private val activity: ComponentActivity) : NostrSigner {
    private var pending: CompletableDeferred<ActivityResult>? = null

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pending?.complete(result)
        pending = null
    }

    override fun installed(): Boolean =
        activity.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME)), 0).isNotEmpty()

    override fun isInstalled(packageName: String): Boolean = runCatching {
        activity.packageManager.getPackageInfo(packageName, 0)
    }.isSuccess

    /** The user picks the signer in the system chooser; only the package that answers is trusted. */
    override suspend fun connect(): SignerInfo? {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME)).putExtra("type", "get_public_key")
        val candidates = activity.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.distinct()
        val data = launch(if (candidates.size > 1) Intent.createChooser(intent, null) else intent) ?: return null
        val key = (data.getStringExtra("result") ?: data.getStringExtra("signature"))?.let(Nip19::pubkey) ?: return null
        val pkg = (data.getStringExtra("package") ?: candidates.singleOrNull())?.takeIf { it in candidates } ?: return null
        val label = runCatching {
            activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrNull()
        return SignerInfo(key, pkg, label)
    }

    override suspend fun sign(unsignedJson: String, id: String, signer: SignerInfo): String? {
        // Pre-approved ("remember my choice") signing goes through the content resolver, with no app switch.
        when (val silent = resolverSign(unsignedJson, signer)) {
            is Silent.Answer -> return silent.value
            Silent.Rejected -> return null
            Silent.Unavailable -> Unit
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SCHEME + unsignedJson))
            .setPackage(signer.packageName)
            .putExtra("type", "sign_event")
            .putExtra("id", id)
            .putExtra("current_user", signer.pubkey)
        val data = launch(intent) ?: return null
        // The signed event when the signer gives it, else the bare signature: both are checked.
        return data.getStringExtra("event") ?: data.getStringExtra("result") ?: data.getStringExtra("signature")
    }

    private sealed interface Silent {
        data class Answer(val value: String) : Silent
        data object Rejected : Silent
        data object Unavailable : Silent
    }

    private suspend fun resolverSign(unsignedJson: String, signer: SignerInfo): Silent = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse("content://${signer.packageName}.SIGN_EVENT")
            activity.contentResolver.query(uri, arrayOf(unsignedJson, "", signer.pubkey), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use Silent.Unavailable
                if (c.getColumnIndex("rejected") >= 0) return@use Silent.Rejected
                listOf("event", "result", "signature").firstNotNullOfOrNull { col ->
                    c.getColumnIndex(col).takeIf { it >= 0 }?.let(c::getString)?.takeIf { it.isNotBlank() }
                }?.let { Silent.Answer(it) } ?: Silent.Unavailable
            } ?: Silent.Unavailable
        } catch (_: Exception) {
            Silent.Unavailable
        }
    }

    private suspend fun launch(intent: Intent): Intent? {
        pending?.cancel()
        val wait = CompletableDeferred<ActivityResult>()
        pending = wait
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            pending = null
            return null
        }
        val result = wait.await()
        return result.data.takeIf { result.resultCode == Activity.RESULT_OK }
    }

    private companion object {
        const val SCHEME = "nostrsigner:"
    }
}
