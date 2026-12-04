package com.directlink.p2p

import androidx.activity.ComponentActivity
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import org.webrtc.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var codeView: TextView
    private lateinit var qrView: ImageView
    private lateinit var messageInput: EditText
    private lateinit var logView: TextView
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var channel: DataChannel? = null
    private var pendingRole = "offer"

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) handleSignal(result.contents)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        initializeWebRtc()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "DirectLink"
            textSize = 30f
            gravity = Gravity.CENTER
        }, match())
        status = TextView(this).apply {
            text = "تهيئة الاتصال..."
            textSize = 16f
            gravity = Gravity.CENTER
        }
        root.addView(status, match())
        val create = Button(this).apply {
            text = "إنشاء اتصال جديد (عرض QR)"
            setOnClickListener { createOffer() }
        }
        root.addView(create, match())
        val scanOffer = Button(this).apply {
            text = "مسح رمز الطرف الآخر"
            setOnClickListener { scanCode() }
        }
        root.addView(scanOffer, match())
        qrView = ImageView(this).apply { adjustViewBounds = true }
        root.addView(qrView, LinearLayout.LayoutParams(520, 520))
        codeView = TextView(this).apply { text = "رمز الاقتران سيظهر هنا"; textSize = 11f }
        root.addView(codeView, match())
        root.addView(TextView(this).apply { text = "الرسائل المباشرة"; textSize = 20f }, match())
        logView = TextView(this).apply { text = "لم يتم الاتصال بعد" }
        root.addView(ScrollView(this).apply { addView(logView) },
            LinearLayout.LayoutParams(-1, 0, 1f))
        messageInput = EditText(this).apply { hint = "اكتب رسالة..." }
        root.addView(messageInput, match())
        root.addView(Button(this).apply {
            text = "إرسال"
            setOnClickListener {
                val value = messageInput.text.toString()
                val dc = channel
                if (value.isNotBlank() && dc != null && dc.state() == DataChannel.State.OPEN) {
                    dc.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(value.toByteArray()), false))
                    append("أنا: $value")
                    messageInput.text.clear()
                } else append("القناة غير متصلة بعد")
            }
        }, match())
        setContentView(root)
    }

    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun initializeWebRtc() {
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions()
            )
            factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
            status.text = "جاهز — أنشئ اتصالاً أو امسح رمز الطرف الآخر"
        } catch (e: Exception) {
            status.text = "تعذر تهيئة WebRTC: ${e.message}"
        }
    }

    private fun newPeer(): PeerConnection? {
        val f = factory ?: return null
        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }
        return f.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                runOnUiThread {
                    status.text = "حالة الاتصال: $state"
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {
                dataChannel?.let { attachChannel(it) }
            }
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        })
    }

    private fun attachChannel(dc: DataChannel) {
        channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {
                runOnUiThread { status.text = "قناة البيانات: ${dc.state()}" }
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (!buffer.binary) {
                    val bytes = ByteArray(buffer.data.remaining())
                    buffer.data.get(bytes)
                    runOnUiThread { append("الطرف الآخر: ${String(bytes)}") }
                }
            }
        })
    }

    private fun createOffer() {
        peer?.close()
        peer = newPeer()
        val pc = peer ?: return
        attachChannel(pc.createDataChannel("directlink-chat", DataChannel.Init()))
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(SimpleSdpObserver(), desc)
                android.os.Handler(mainLooper).postDelayed({
                    val sdp = pc.localDescription?.description ?: return@postDelayed
                    showSignal(JSONObject().put("type", "offer").put("sdp", sdp).toString())
                    status.text = "اعرض رمز العرض للهاتف الثاني"
                }, 2500)
            }
        }, MediaConstraints())
    }

    private fun scanCode() {
        scanner.launch(ScanOptions().setPrompt("امسح QR الخاص بالهاتف الآخر").setBeepEnabled(false).setOrientationLocked(false))
    }

    private fun handleSignal(raw: String) {
        try {
            val json = JSONObject(raw)
            val type = json.getString("type")
            val sdp = json.getString("sdp")
            if (type == "offer") {
                peer?.close()
                peer = newPeer()
                val pc = peer ?: return
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(desc: SessionDescription?) {
                                if (desc == null) return
                                pc.setLocalDescription(SimpleSdpObserver(), desc)
                                android.os.Handler(mainLooper).postDelayed({
                                    val answer = pc.localDescription?.description ?: return@postDelayed
                                    runOnUiThread {
                                        showSignal(JSONObject().put("type", "answer").put("sdp", answer).toString())
                                        status.text = "اعرض رمز الإجابة للهاتف الأول"
                                    }
                                }, 2500)
                            }
                        }, MediaConstraints())
                    }
                }, SessionDescription(SessionDescription.Type.OFFER, sdp))
            } else if (type == "answer") {
                val pc = peer ?: throw IllegalStateException("أنشئ العرض أولاً على هذا الهاتف")
                pc.setRemoteDescription(SimpleSdpObserver(), SessionDescription(SessionDescription.Type.ANSWER, sdp))
                status.text = "تم استلام الإجابة — جارٍ الاتصال"
            } else throw IllegalArgumentException("نوع رمز غير معروف")
        } catch (e: Exception) {
            status.text = "تعذر قراءة الرمز: ${e.message}"
        }
    }

    private fun showSignal(value: String) {
        codeView.text = value
        try {
            val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 520, 520)
            val bitmap = android.graphics.Bitmap.createBitmap(520, 520, android.graphics.Bitmap.Config.RGB_565)
            for (x in 0 until 520) for (y in 0 until 520) {
                bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
            qrView.setImageBitmap(bitmap)
        } catch (e: Exception) { status.text = "خطأ QR: ${e.message}" }
    }

    private fun append(line: String) { logView.append("\n$line") }

    override fun onDestroy() {
        channel?.dispose()
        peer?.close()
        peer?.dispose()
        factory?.dispose()
        super.onDestroy()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
