package nz.volley.webviewexample

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

private const val HOSTED_PAGE_URL = "https://tally-web-preview-notify-native-291583113477.australia-southeast1.run.app/pay/85pEK3AsV2UeGCebuIIB0"

class MainActivity : ComponentActivity() {

    private var showWebView by mutableStateOf(false)
    private var status by mutableStateOf<String?>(null)

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                Box(
                    Modifier.fillMaxSize().safeDrawingPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showWebView) {
                        PaymentWebView(
                            url = HOSTED_PAGE_URL,
                            onComplete = { s ->
                                status = s
                                main.postDelayed({ showWebView = false }, 10000)
                            },
                            onClose = { showWebView = false },
                        )
                    } else {
                        Column(
                            Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Button(onClick = { status = null; showWebView = true }) {
                                Text("Pay by bank")
                            }
                            status?.let { Text(it) }
                        }
                    }
                }
            }
        }
    }

    // App Link return: the browser redirects to
    // https://volley-merchant-demo.fly.dev/return after payment, which brings this
    // (singleTask) activity to the front with the webview still open and polling.
    // We don't need to act on the URL — polling delivers the result — but log it
    // so the return is visible during testing.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Log.d("VolleyBank", "onNewIntent (app link return): ${intent.data}")
    }

    // Open the bank URL in its own task so the bank app / its consent tab is a
    // separate surface, not stacked on (and badged with) our task.
    private fun openBank(url: String) {
        Log.d("VolleyBank", "openBank url=$url")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            }
        }
        try {
            startActivity(intent)
            Log.d("VolleyBank", "started in new task (non-browser)")
        } catch (e: ActivityNotFoundException) {
            Log.w("VolleyBank", "no non-browser handler, falling back", e)
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    private fun PaymentWebView(url: String, onComplete: (String) -> Unit, onClose: () -> Unit) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        addJavascriptInterface(Bridge(onComplete), "VolleyWebview")
                        WebView.setWebContentsDebuggingEnabled(true) // chrome://inspect
                        loadUrl(url)
                    }
                },
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close")
            }
        }
    }

    // One channel from the page. The JS calls window.VolleyWebview.onMessage(json)
    // with a "type"-tagged payload:
    //   { "type": "redirect", "url": "..." }
    //   { "type": "complete", "status": "...", "bank": "...", "paymentId": "..." }
    private inner class Bridge(val onComplete: (String) -> Unit) {
        @JavascriptInterface
        fun onMessage(json: String) {
            Log.d("VolleyBank", "onMessage: $json")
            val msg = JSONObject(json)
            when (msg.optString("type")) {
                "redirect" -> main.post { openBank(msg.getString("url")) }
                "complete" -> main.post { onComplete(msg.optString("status")) }
            }
        }
    }
}