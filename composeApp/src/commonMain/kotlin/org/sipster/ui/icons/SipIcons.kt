package org.sipster.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Hand-crafted Material 3 vector icon set containing the exact 32 icons used by SIPster.
 * Avoids pulling `material-icons-extended` to keep the release APK compact (< 15 MB).
 */
object SipIcons {
    private val FillBrush = SolidColor(Color.Black)

    val Add: ImageVector by lazy {
        icon("add") {
            moveTo(19f, 13f)
            horizontalLineTo(13f)
            verticalLineTo(19f)
            horizontalLineTo(11f)
            verticalLineTo(13f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(11f)
            verticalLineTo(5f)
            horizontalLineTo(13f)
            verticalLineTo(11f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            close()
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("arrow_back") {
            moveTo(20f, 11f)
            horizontalLineTo(7.83f)
            lineTo(13.42f, 5.41f)
            lineTo(12f, 4f)
            lineTo(4f, 12f)
            lineTo(12f, 20f)
            lineTo(13.41f, 18.59f)
            lineTo(7.83f, 13f)
            horizontalLineTo(20f)
            verticalLineTo(11f)
            close()
        }
    }

    val Backspace: ImageVector by lazy {
        icon("backspace") {
            moveTo(22f, 3f)
            horizontalLineTo(7f)
            curveTo(6.31f, 3f, 5.77f, 3.35f, 5.41f, 3.88f)
            lineTo(0f, 12f)
            lineTo(5.41f, 20.11f)
            curveTo(5.77f, 20.64f, 6.31f, 21f, 7f, 21f)
            horizontalLineTo(22f)
            curveTo(23.1f, 21f, 24f, 20.1f, 24f, 19f)
            verticalLineTo(5f)
            curveTo(24f, 3.9f, 23.1f, 3f, 22f, 3f)
            close()
            moveTo(22f, 19f)
            horizontalLineTo(7.07f)
            lineTo(2.4f, 12f)
            lineTo(7.06f, 5f)
            horizontalLineTo(22f)
            verticalLineTo(19f)
            close()
            moveTo(10.41f, 17f)
            lineTo(14f, 13.41f)
            lineTo(17.59f, 17f)
            lineTo(19f, 15.59f)
            lineTo(15.41f, 12f)
            lineTo(19f, 8.41f)
            lineTo(17.59f, 7f)
            lineTo(14f, 10.59f)
            lineTo(10.41f, 7f)
            lineTo(9f, 8.41f)
            lineTo(12.59f, 12f)
            lineTo(9f, 15.59f)
            close()
        }
    }

    val BarChart: ImageVector by lazy {
        icon("bar_chart") {
            moveTo(4f, 9f)
            horizontalLineTo(8f)
            verticalLineTo(20f)
            horizontalLineTo(4f)
            verticalLineTo(9f)
            close()
            moveTo(10f, 4f)
            horizontalLineTo(14f)
            verticalLineTo(20f)
            horizontalLineTo(10f)
            verticalLineTo(4f)
            close()
            moveTo(16f, 13f)
            horizontalLineTo(20f)
            verticalLineTo(20f)
            horizontalLineTo(16f)
            verticalLineTo(13f)
            close()
        }
    }

    val BluetoothAudio: ImageVector by lazy {
        icon("bluetooth_audio") {
            moveTo(14.24f, 12.01f)
            lineTo(16.56f, 14.33f)
            curveTo(16.84f, 13.61f, 17f, 12.82f, 17f, 12f)
            curveTo(17f, 11.18f, 16.84f, 10.39f, 16.56f, 9.67f)
            lineTo(14.24f, 12.01f)
            close()
            moveTo(19.53f, 6.71f)
            lineTo(18.27f, 7.97f)
            curveTo(18.9f, 9.17f, 19.25f, 10.54f, 19.25f, 12f)
            curveTo(19.25f, 13.46f, 18.9f, 14.83f, 18.27f, 16.03f)
            lineTo(19.53f, 17.29f)
            curveTo(20.46f, 15.75f, 21f, 13.94f, 21f, 12f)
            curveTo(21f, 10.06f, 20.46f, 8.25f, 19.53f, 6.71f)
            close()
            moveTo(15.71f, 7.71f)
            lineTo(10f, 2f)
            horizontalLineTo(9f)
            verticalLineTo(9.59f)
            lineTo(4.41f, 5f)
            lineTo(3f, 6.41f)
            lineTo(8.59f, 12f)
            lineTo(3f, 17.59f)
            lineTo(4.41f, 19f)
            lineTo(9f, 14.41f)
            verticalLineTo(22f)
            horizontalLineTo(10f)
            lineTo(15.71f, 16.29f)
            lineTo(11.41f, 12f)
            lineTo(15.71f, 7.71f)
            close()
            moveTo(11f, 5.83f)
            lineTo(12.88f, 7.71f)
            lineTo(11f, 9.59f)
            verticalLineTo(5.83f)
            close()
            moveTo(12.88f, 16.29f)
            lineTo(11f, 18.17f)
            verticalLineTo(14.41f)
            lineTo(12.88f, 16.29f)
            close()
        }
    }

    val Call: ImageVector by lazy {
        icon("call") {
            moveTo(20.01f, 15.38f)
            curveTo(18.78f, 15.38f, 17.59f, 15.18f, 16.48f, 14.82f)
            curveTo(16.13f, 14.7f, 15.74f, 14.79f, 15.47f, 15.06f)
            lineTo(13.9f, 17.03f)
            curveTo(11.07f, 15.68f, 8.42f, 13.13f, 7.01f, 10.2f)
            lineTo(8.96f, 8.54f)
            curveTo(9.23f, 8.26f, 9.31f, 7.87f, 9.2f, 7.52f)
            curveTo(8.83f, 6.41f, 8.64f, 5.22f, 8.64f, 3.99f)
            curveTo(8.64f, 3.45f, 8.19f, 3f, 7.65f, 3f)
            horizontalLineTo(4.19f)
            curveTo(3.65f, 3f, 3f, 3.24f, 3f, 3.99f)
            curveTo(3f, 13.28f, 10.73f, 21f, 20.01f, 21f)
            curveTo(20.72f, 21f, 21f, 20.37f, 21f, 19.82f)
            verticalLineTo(16.37f)
            curveTo(21f, 15.83f, 20.55f, 15.38f, 20.01f, 15.38f)
            close()
        }
    }

    val CallEnd: ImageVector by lazy {
        icon("call_end") {
            moveTo(12f, 9f)
            curveTo(10.4f, 9f, 8.85f, 9.25f, 7.4f, 9.72f)
            verticalLineTo(12.82f)
            curveTo(7.4f, 13.21f, 7.17f, 13.56f, 6.84f, 13.72f)
            curveTo(5.86f, 14.21f, 4.97f, 14.84f, 4.18f, 15.57f)
            curveTo(4f, 15.75f, 3.75f, 15.85f, 3.48f, 15.85f)
            curveTo(3.2f, 15.85f, 2.95f, 15.74f, 2.77f, 15.56f)
            lineTo(0.29f, 13.08f)
            curveTo(0.11f, 12.9f, 0f, 12.65f, 0f, 12.37f)
            curveTo(0f, 12.09f, 0.11f, 11.84f, 0.29f, 11.66f)
            curveTo(3.34f, 8.78f, 7.46f, 7f, 12f, 7f)
            curveTo(16.54f, 7f, 20.66f, 8.78f, 23.71f, 11.66f)
            curveTo(23.89f, 11.84f, 24f, 12.09f, 24f, 12.37f)
            curveTo(24f, 12.65f, 23.89f, 12.9f, 23.71f, 13.08f)
            lineTo(21.23f, 15.56f)
            curveTo(21.05f, 15.74f, 20.8f, 15.85f, 20.52f, 15.85f)
            curveTo(20.25f, 15.85f, 20f, 15.75f, 19.82f, 15.57f)
            curveTo(19.03f, 14.84f, 18.14f, 14.21f, 17.16f, 13.72f)
            curveTo(16.83f, 13.56f, 16.6f, 13.21f, 16.6f, 12.82f)
            verticalLineTo(9.72f)
            curveTo(15.15f, 9.25f, 13.6f, 9f, 12f, 9f)
            close()
        }
    }

    val CallMade: ImageVector by lazy {
        icon("call_made") {
            moveTo(9f, 5f)
            verticalLineTo(7f)
            horizontalLineTo(15.59f)
            lineTo(4f, 18.59f)
            lineTo(5.41f, 20f)
            lineTo(17f, 8.41f)
            verticalLineTo(15f)
            horizontalLineTo(19f)
            verticalLineTo(5f)
            horizontalLineTo(9f)
            close()
        }
    }

    val CallReceived: ImageVector by lazy {
        icon("call_received") {
            moveTo(20f, 5.41f)
            lineTo(18.59f, 4f)
            lineTo(7f, 15.59f)
            verticalLineTo(9f)
            horizontalLineTo(5f)
            verticalLineTo(19f)
            horizontalLineTo(15f)
            verticalLineTo(17f)
            horizontalLineTo(8.41f)
            lineTo(20f, 5.41f)
            close()
        }
    }

    val ChatBubbleOutline: ImageVector by lazy {
        icon("chat_bubble_outline") {
            moveTo(20f, 2f)
            horizontalLineTo(4f)
            curveTo(2.9f, 2f, 2f, 2.9f, 2f, 4f)
            verticalLineTo(22f)
            lineTo(6f, 18f)
            horizontalLineTo(20f)
            curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
            verticalLineTo(4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
            close()
            moveTo(20f, 16f)
            horizontalLineTo(6f)
            lineTo(4f, 18f)
            verticalLineTo(4f)
            horizontalLineTo(20f)
            verticalLineTo(16f)
            close()
        }
    }

    val Check: ImageVector by lazy {
        icon("check") {
            moveTo(9f, 16.17f)
            lineTo(4.83f, 12f)
            lineTo(3.41f, 13.41f)
            lineTo(9f, 19f)
            lineTo(21f, 7f)
            lineTo(19.59f, 5.59f)
            lineTo(9f, 16.17f)
            close()
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("chevron_right") {
            moveTo(10f, 6f)
            lineTo(8.59f, 7.41f)
            lineTo(13.17f, 12f)
            lineTo(8.59f, 16.59f)
            lineTo(10f, 18f)
            lineTo(16f, 12f)
            lineTo(10f, 6f)
            close()
        }
    }

    val Circle: ImageVector by lazy {
        icon("circle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
            close()
        }
    }

    val CloudUpload: ImageVector by lazy {
        icon("cloud_upload") {
            moveTo(19.35f, 10.04f)
            curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
            curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
            curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
            curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
            horizontalLineTo(19f)
            curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
            curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
            close()
            moveTo(19f, 18f)
            horizontalLineTo(6f)
            curveTo(3.79f, 18f, 2f, 16.21f, 2f, 14f)
            curveTo(2f, 11.95f, 3.53f, 10.24f, 5.56f, 10.03f)
            lineTo(6.63f, 9.92f)
            lineTo(7.13f, 8.97f)
            curveTo(8.08f, 7.14f, 9.94f, 6f, 12f, 6f)
            curveTo(14.62f, 6f, 16.88f, 7.86f, 17.39f, 10.43f)
            lineTo(17.69f, 11.93f)
            lineTo(19.22f, 12.04f)
            curveTo(20.78f, 12.14f, 22f, 13.45f, 22f, 15f)
            curveTo(22f, 16.65f, 20.65f, 18f, 19f, 18f)
            close()
            moveTo(8f, 13f)
            horizontalLineTo(10.55f)
            verticalLineTo(16f)
            horizontalLineTo(13.45f)
            verticalLineTo(13f)
            horizontalLineTo(16f)
            lineTo(12f, 9f)
            lineTo(8f, 13f)
            close()
        }
    }

    val ContentPaste: ImageVector by lazy {
        icon("content_paste") {
            moveTo(19f, 2f)
            horizontalLineTo(14.82f)
            curveTo(14.4f, 0.84f, 13.3f, 0f, 12f, 0f)
            curveTo(10.7f, 0f, 9.6f, 0.84f, 9.18f, 2f)
            horizontalLineTo(5f)
            curveTo(3.9f, 2f, 3f, 2.9f, 3f, 4f)
            verticalLineTo(20f)
            curveTo(3f, 21.1f, 3.9f, 22f, 5f, 22f)
            horizontalLineTo(19f)
            curveTo(20.1f, 22f, 21f, 21.1f, 21f, 20f)
            verticalLineTo(4f)
            curveTo(21f, 2.9f, 20.1f, 2f, 19f, 2f)
            close()
            moveTo(12f, 2f)
            curveTo(12.55f, 2f, 13f, 2.45f, 13f, 3f)
            curveTo(13f, 3.55f, 12.55f, 4f, 12f, 4f)
            curveTo(11.45f, 4f, 11f, 3.55f, 11f, 3f)
            curveTo(11f, 2.45f, 11.45f, 2f, 12f, 2f)
            close()
            moveTo(19f, 20f)
            horizontalLineTo(5f)
            verticalLineTo(4f)
            horizontalLineTo(7f)
            verticalLineTo(7f)
            horizontalLineTo(17f)
            verticalLineTo(4f)
            horizontalLineTo(19f)
            verticalLineTo(20f)
            close()
        }
    }

    val Dialpad: ImageVector by lazy {
        icon("dialpad") {
            // 3x3 + 1 bottom center dot grid
            dot(6f, 4f, 2f)
            dot(12f, 4f, 2f)
            dot(18f, 4f, 2f)
            dot(6f, 10f, 2f)
            dot(12f, 10f, 2f)
            dot(18f, 10f, 2f)
            dot(6f, 16f, 2f)
            dot(12f, 16f, 2f)
            dot(18f, 16f, 2f)
            dot(12f, 21.5f, 2f)
        }
    }

    val ExpandMore: ImageVector by lazy {
        icon("expand_more") {
            moveTo(16.59f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(7.41f, 8.59f)
            lineTo(6f, 10f)
            lineTo(12f, 16f)
            lineTo(18f, 10f)
            lineTo(16.59f, 8.59f)
            close()
        }
    }

    val GraphicEq: ImageVector by lazy {
        icon("graphic_eq") {
            moveTo(7f, 18f)
            horizontalLineTo(9f)
            verticalLineTo(6f)
            horizontalLineTo(7f)
            verticalLineTo(18f)
            close()
            moveTo(11f, 22f)
            horizontalLineTo(13f)
            verticalLineTo(2f)
            horizontalLineTo(11f)
            verticalLineTo(22f)
            close()
            moveTo(3f, 14f)
            horizontalLineTo(5f)
            verticalLineTo(10f)
            horizontalLineTo(3f)
            verticalLineTo(14f)
            close()
            moveTo(15f, 18f)
            horizontalLineTo(17f)
            verticalLineTo(6f)
            horizontalLineTo(15f)
            verticalLineTo(18f)
            close()
            moveTo(19f, 10f)
            verticalLineTo(14f)
            horizontalLineTo(21f)
            verticalLineTo(10f)
            horizontalLineTo(19f)
            close()
        }
    }

    val HeadsetMic: ImageVector by lazy {
        icon("headset_mic") {
            moveTo(12f, 1f)
            curveTo(7.03f, 1f, 3f, 5.03f, 3f, 10f)
            verticalLineTo(17f)
            curveTo(3f, 18.66f, 4.34f, 20f, 6f, 20f)
            horizontalLineTo(9f)
            verticalLineTo(12f)
            horizontalLineTo(5f)
            verticalLineTo(10f)
            curveTo(5f, 6.13f, 8.13f, 3f, 12f, 3f)
            curveTo(15.87f, 3f, 19f, 6.13f, 19f, 10f)
            verticalLineTo(12f)
            horizontalLineTo(15f)
            verticalLineTo(20f)
            horizontalLineTo(19f)
            verticalLineTo(21f)
            horizontalLineTo(12f)
            verticalLineTo(23f)
            horizontalLineTo(18f)
            curveTo(19.66f, 23f, 21f, 21.66f, 21f, 20f)
            verticalLineTo(10f)
            curveTo(21f, 5.03f, 16.97f, 1f, 12f, 1f)
            close()
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("keyboard") {
            moveTo(20f, 5f)
            horizontalLineTo(4f)
            curveTo(2.9f, 5f, 2.01f, 5.9f, 2.01f, 7f)
            lineTo(2f, 17f)
            curveTo(2f, 18.1f, 2.9f, 19f, 4f, 19f)
            horizontalLineTo(20f)
            curveTo(21.1f, 19f, 22f, 18.1f, 22f, 17f)
            verticalLineTo(7f)
            curveTo(22f, 5.9f, 21.1f, 5f, 20f, 5f)
            close()
            moveTo(20f, 17f)
            horizontalLineTo(4f)
            verticalLineTo(7f)
            horizontalLineTo(20f)
            verticalLineTo(17f)
            close()
            moveTo(11f, 8f)
            horizontalLineTo(13f)
            verticalLineTo(10f)
            horizontalLineTo(11f)
            close()
            moveTo(11f, 11f)
            horizontalLineTo(13f)
            verticalLineTo(13f)
            horizontalLineTo(11f)
            close()
            moveTo(8f, 8f)
            horizontalLineTo(10f)
            verticalLineTo(10f)
            horizontalLineTo(8f)
            close()
            moveTo(8f, 11f)
            horizontalLineTo(10f)
            verticalLineTo(13f)
            horizontalLineTo(8f)
            close()
            moveTo(7f, 13f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(7f)
            close()
            moveTo(7f, 10f)
            horizontalLineTo(5f)
            verticalLineTo(8f)
            horizontalLineTo(7f)
            close()
            moveTo(8f, 14f)
            horizontalLineTo(16f)
            verticalLineTo(16f)
            horizontalLineTo(8f)
            close()
            moveTo(14f, 11f)
            horizontalLineTo(16f)
            verticalLineTo(13f)
            horizontalLineTo(14f)
            close()
            moveTo(14f, 8f)
            horizontalLineTo(16f)
            verticalLineTo(10f)
            horizontalLineTo(14f)
            close()
            moveTo(17f, 11f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            horizontalLineTo(17f)
            close()
            moveTo(17f, 8f)
            horizontalLineTo(19f)
            verticalLineTo(10f)
            horizontalLineTo(17f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        icon("lock") {
            moveTo(18f, 8f)
            horizontalLineTo(17f)
            verticalLineTo(6f)
            curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
            curveTo(9.24f, 1f, 7f, 3.24f, 7f, 6f)
            verticalLineTo(8f)
            horizontalLineTo(6f)
            curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f)
            verticalLineTo(20f)
            curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
            horizontalLineTo(18f)
            curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
            verticalLineTo(10f)
            curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f)
            close()
            moveTo(9f, 6f)
            curveTo(9f, 4.34f, 10.34f, 3f, 12f, 3f)
            curveTo(13.66f, 3f, 15f, 4.34f, 15f, 6f)
            verticalLineTo(8f)
            horizontalLineTo(9f)
            verticalLineTo(6f)
            close()
            moveTo(18f, 20f)
            horizontalLineTo(6f)
            verticalLineTo(10f)
            horizontalLineTo(18f)
            verticalLineTo(20f)
            close()
            moveTo(12f, 17f)
            curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
            curveTo(14f, 13.9f, 13.1f, 13f, 12f, 13f)
            curveTo(10.9f, 13f, 10f, 13.9f, 10f, 15f)
            curveTo(10f, 16.1f, 10.9f, 17f, 12f, 17f)
            close()
        }
    }

    val Mic: ImageVector by lazy {
        icon("mic") {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
            moveTo(11f, 5f)
            curveTo(11f, 4.45f, 11.45f, 4f, 12f, 4f)
            curveTo(12.55f, 4f, 13f, 4.45f, 13f, 5f)
            verticalLineTo(11f)
            curveTo(13f, 11.55f, 12.55f, 12f, 12f, 12f)
            curveTo(11.45f, 12f, 11f, 11.55f, 11f, 11f)
            verticalLineTo(5f)
            close()
            moveTo(17f, 11f)
            curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f)
            curveTo(9.24f, 16f, 7f, 13.76f, 7f, 11f)
            horizontalLineTo(5f)
            curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            verticalLineTo(17.92f)
            curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f)
            horizontalLineTo(17f)
            close()
        }
    }

    val MicOff: ImageVector by lazy {
        icon("mic_off") {
            moveTo(19f, 11f)
            horizontalLineTo(17.3f)
            curveTo(17.3f, 11.74f, 17.14f, 12.43f, 16.87f, 13.05f)
            lineTo(18.1f, 14.28f)
            curveTo(18.66f, 13.3f, 19f, 12.19f, 19f, 11f)
            close()
            moveTo(14.98f, 11.17f)
            curveTo(14.98f, 11.11f, 15f, 11.06f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(5.18f)
            lineTo(14.98f, 11.17f)
            close()
            moveTo(4.27f, 3f)
            lineTo(3f, 4.27f)
            lineTo(9.01f, 10.28f)
            verticalLineTo(11f)
            curveTo(9.01f, 12.66f, 10.34f, 14f, 12f, 14f)
            curveTo(12.22f, 14f, 12.44f, 13.97f, 12.65f, 13.92f)
            lineTo(14.31f, 15.58f)
            curveTo(13.6f, 15.91f, 12.81f, 16.1f, 12f, 16.1f)
            curveTo(9.24f, 16.1f, 6.7f, 14f, 6.7f, 11f)
            horizontalLineTo(5f)
            curveTo(5f, 14.41f, 7.72f, 17.23f, 11f, 17.72f)
            verticalLineTo(21f)
            horizontalLineTo(13f)
            verticalLineTo(17.72f)
            curveTo(13.91f, 17.59f, 14.77f, 17.27f, 15.54f, 16.81f)
            lineTo(19.73f, 21f)
            lineTo(21f, 19.73f)
            lineTo(4.27f, 3f)
            close()
        }
    }

    val Notifications: ImageVector by lazy {
        icon("notifications") {
            moveTo(12f, 22f)
            curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
            horizontalLineTo(10f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
            close()
            moveTo(18f, 16f)
            verticalLineTo(11f)
            curveTo(18f, 7.93f, 16.37f, 5.36f, 13.5f, 4.68f)
            verticalLineTo(4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
            verticalLineTo(4.68f)
            curveTo(7.64f, 5.36f, 6f, 7.92f, 6f, 11f)
            verticalLineTo(16f)
            lineTo(4f, 18f)
            verticalLineTo(19f)
            horizontalLineTo(20f)
            verticalLineTo(18f)
            lineTo(18f, 16f)
            close()
            moveTo(16f, 17f)
            horizontalLineTo(8f)
            verticalLineTo(11f)
            curveTo(8f, 8.52f, 9.51f, 6.5f, 12f, 6.5f)
            curveTo(14.49f, 6.5f, 16f, 8.52f, 16f, 11f)
            verticalLineTo(17f)
            close()
        }
    }

    val NotificationsOff: ImageVector by lazy {
        icon("notifications_off") {
            moveTo(12f, 22f)
            curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f)
            horizontalLineTo(10f)
            curveTo(10f, 21.1f, 10.9f, 22f, 12f, 22f)
            close()
            moveTo(18f, 11f)
            curveTo(18f, 7.93f, 16.37f, 5.36f, 13.5f, 4.68f)
            verticalLineTo(4f)
            curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
            curveTo(11.17f, 2.5f, 10.5f, 3.17f, 10.5f, 4f)
            verticalLineTo(4.68f)
            curveTo(9.81f, 4.84f, 9.18f, 5.13f, 8.63f, 5.52f)
            lineTo(18f, 14.89f)
            verticalLineTo(11f)
            close()
            moveTo(5.41f, 3.35f)
            lineTo(4f, 4.76f)
            lineTo(6.81f, 7.57f)
            curveTo(6.29f, 8.59f, 6f, 9.75f, 6f, 11f)
            verticalLineTo(16f)
            lineTo(4f, 18f)
            verticalLineTo(19f)
            horizontalLineTo(17.24f)
            lineTo(19.24f, 21f)
            lineTo(20.65f, 19.59f)
            lineTo(5.41f, 3.35f)
            close()
            moveTo(8f, 17f)
            verticalLineTo(11f)
            curveTo(8f, 10.33f, 8.12f, 9.7f, 8.33f, 9.13f)
            lineTo(15.2f, 16f)
            horizontalLineTo(8f)
            verticalLineTo(17f)
            close()
        }
    }

    val Pause: ImageVector by lazy {
        icon("pause") {
            moveTo(6f, 19f)
            horizontalLineTo(10f)
            verticalLineTo(5f)
            horizontalLineTo(6f)
            verticalLineTo(19f)
            close()
            moveTo(14f, 5f)
            verticalLineTo(19f)
            horizontalLineTo(18f)
            verticalLineTo(5f)
            horizontalLineTo(14f)
            close()
        }
    }

    val Person: ImageVector by lazy {
        icon("person") {
            moveTo(12f, 12f)
            curveTo(14.21f, 12f, 16f, 10.21f, 16f, 8f)
            curveTo(16f, 5.79f, 14.21f, 4f, 12f, 4f)
            curveTo(9.79f, 4f, 8f, 5.79f, 8f, 8f)
            curveTo(8f, 10.21f, 9.79f, 12f, 12f, 12f)
            close()
            moveTo(12f, 14f)
            curveTo(9.33f, 14f, 4f, 15.34f, 4f, 18f)
            verticalLineTo(20f)
            horizontalLineTo(20f)
            verticalLineTo(18f)
            curveTo(20f, 15.34f, 14.67f, 14f, 12f, 14f)
            close()
        }
    }

    val PhoneForwarded: ImageVector by lazy {
        icon("phone_forwarded") {
            moveTo(18f, 11f)
            lineTo(23f, 6f)
            lineTo(18f, 1f)
            verticalLineTo(4f)
            horizontalLineTo(14f)
            verticalLineTo(8f)
            horizontalLineTo(18f)
            verticalLineTo(11f)
            close()
            moveTo(20.01f, 15.38f)
            curveTo(18.78f, 15.38f, 17.59f, 15.18f, 16.48f, 14.82f)
            curveTo(16.13f, 14.7f, 15.74f, 14.79f, 15.47f, 15.06f)
            lineTo(13.9f, 17.03f)
            curveTo(11.07f, 15.68f, 8.42f, 13.13f, 7.01f, 10.2f)
            lineTo(8.96f, 8.54f)
            curveTo(9.23f, 8.26f, 9.31f, 7.87f, 9.2f, 7.52f)
            curveTo(8.83f, 6.41f, 8.64f, 5.22f, 8.64f, 3.99f)
            curveTo(8.64f, 3.45f, 8.19f, 3f, 7.65f, 3f)
            horizontalLineTo(4.19f)
            curveTo(3.65f, 3f, 3f, 3.24f, 3f, 3.99f)
            curveTo(3f, 13.28f, 10.73f, 21f, 20.01f, 21f)
            curveTo(20.72f, 21f, 21f, 20.37f, 21f, 19.82f)
            verticalLineTo(16.37f)
            curveTo(21f, 15.83f, 20.55f, 15.38f, 20.01f, 15.38f)
            close()
        }
    }

    val RadioButtonChecked: ImageVector by lazy {
        icon("radio_button_checked") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            close()
            dot(12f, 12f, 5f)
        }
    }

    val Refresh: ImageVector by lazy {
        icon("refresh") {
            moveTo(17.65f, 6.35f)
            curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            curveTo(7.58f, 4f, 4.01f, 7.58f, 4.01f, 12f)
            curveTo(4.01f, 16.42f, 7.58f, 20f, 12f, 20f)
            curveTo(15.73f, 20f, 18.84f, 17.45f, 19.73f, 14f)
            horizontalLineTo(17.65f)
            curveTo(16.83f, 16.33f, 14.61f, 18f, 12f, 18f)
            curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
            curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
            curveTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f)
            lineTo(13f, 11f)
            horizontalLineTo(20f)
            verticalLineTo(4f)
            lineTo(17.65f, 6.35f)
            close()
        }
    }

    val Schedule: ImageVector by lazy {
        icon("schedule") {
            moveTo(11.99f, 2f)
            curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.47f, 22f, 11.99f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 11.99f, 2f)
            close()
            moveTo(12f, 20f)
            curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            close()
            moveTo(12.5f, 7f)
            horizontalLineTo(11f)
            verticalLineTo(13f)
            lineTo(16.25f, 16.15f)
            lineTo(17f, 14.92f)
            lineTo(12.5f, 12.25f)
            verticalLineTo(7f)
            close()
        }
    }

    val Settings: ImageVector by lazy {
        icon("settings") {
            moveTo(19.14f, 12.94f)
            curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
            curveTo(19.2f, 11.68f, 19.18f, 11.36f, 19.13f, 11.06f)
            lineTo(21.16f, 9.48f)
            curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
            lineTo(19.36f, 5.55f)
            curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
            lineTo(16.38f, 6.29f)
            curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
            lineTo(14.4f, 2.81f)
            curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
            horizontalLineTo(10.08f)
            curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f)
            lineTo(9.25f, 5.35f)
            curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
            lineTo(5.24f, 5.33f)
            curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f)
            lineTo(2.74f, 8.87f)
            curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
            lineTo(4.89f, 11.06f)
            curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
            curveTo(4.8f, 12.31f, 4.82f, 12.64f, 4.87f, 12.94f)
            lineTo(2.84f, 14.52f)
            curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
            lineTo(4.64f, 18.45f)
            curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
            lineTo(7.62f, 17.71f)
            curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
            lineTo(9.6f, 21.19f)
            curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
            horizontalLineTo(13.92f)
            curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
            lineTo(14.75f, 18.65f)
            curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
            lineTo(18.76f, 18.67f)
            curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
            lineTo(21.27f, 15.13f)
            curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f)
            lineTo(19.14f, 12.94f)
            close()
            moveTo(12f, 15.6f)
            curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
            curveTo(8.4f, 10.02f, 10.02f, 8.4f, 12f, 8.4f)
            curveTo(13.98f, 8.4f, 15.6f, 10.02f, 15.6f, 12f)
            curveTo(15.6f, 13.98f, 13.98f, 15.6f, 12f, 15.6f)
            close()
        }
    }

    val VolumeUp: ImageVector by lazy {
        icon("volume_up") {
            moveTo(3f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
            moveTo(16.5f, 12f)
            curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
            verticalLineTo(16.02f)
            curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
            close()
            moveTo(14f, 3.23f)
            verticalLineTo(5.29f)
            curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
            curveTo(19f, 15.17f, 16.89f, 17.85f, 14f, 18.71f)
            verticalLineTo(20.77f)
            curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
            curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
            close()
        }
    }

    val Wifi: ImageVector by lazy {
        icon("wifi") {
            moveTo(1f, 9f)
            lineTo(3f, 11f)
            curveTo(7.97f, 6.03f, 16.03f, 6.03f, 21f, 11f)
            lineTo(23f, 9f)
            curveTo(16.93f, 2.93f, 7.08f, 2.93f, 1f, 9f)
            close()
            moveTo(9f, 17f)
            lineTo(12f, 20f)
            lineTo(15f, 17f)
            curveTo(13.35f, 15.34f, 10.66f, 15.34f, 9f, 17f)
            close()
            moveTo(5f, 13f)
            lineTo(7f, 15f)
            curveTo(9.76f, 12.24f, 14.24f, 12.24f, 17f, 15f)
            lineTo(19f, 13f)
            curveTo(15.14f, 9.14f, 8.87f, 9.14f, 5f, 13f)
            close()
        }
    }

    val Search: ImageVector by lazy {
        icon("search") {
            moveTo(15.5f, 14f)
            horizontalLineTo(14.71f)
            lineTo(14.43f, 13.73f)
            curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
            curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
            curveTo(5.91f, 3f, 3f, 5.91f, 3f, 9.5f)
            curveTo(3f, 13.09f, 5.91f, 16f, 9.5f, 16f)
            curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
            lineTo(14f, 14.71f)
            verticalLineTo(15.5f)
            lineTo(19f, 20.49f)
            lineTo(20.49f, 19f)
            lineTo(15.5f, 14f)
            close()
            moveTo(9.5f, 14f)
            curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
            curveTo(5f, 7.01f, 7.01f, 5f, 9.5f, 5f)
            curveTo(11.99f, 5f, 14f, 7.01f, 14f, 9.5f)
            curveTo(14f, 11.99f, 11.99f, 14f, 9.5f, 14f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        icon("close") {
            moveTo(19f, 6.41f)
            lineTo(17.59f, 5f)
            lineTo(12f, 10.59f)
            lineTo(6.41f, 5f)
            lineTo(5f, 6.41f)
            lineTo(10.59f, 12f)
            lineTo(5f, 17.59f)
            lineTo(6.41f, 19f)
            lineTo(12f, 13.41f)
            lineTo(17.59f, 19f)
            lineTo(19f, 17.59f)
            lineTo(13.41f, 12f)
            close()
        }
    }

    val all: Map<String, ImageVector> by lazy {
        linkedMapOf(
            "add" to Add,
            "arrow_back" to ArrowBack,
            "backspace" to Backspace,
            "bar_chart" to BarChart,
            "bluetooth_audio" to BluetoothAudio,
            "call" to Call,
            "call_end" to CallEnd,
            "call_made" to CallMade,
            "call_received" to CallReceived,
            "chat_bubble_outline" to ChatBubbleOutline,
            "check" to Check,
            "chevron_right" to ChevronRight,
            "circle" to Circle,
            "close" to Close,
            "cloud_upload" to CloudUpload,
            "content_paste" to ContentPaste,
            "dialpad" to Dialpad,
            "expand_more" to ExpandMore,
            "graphic_eq" to GraphicEq,
            "headset_mic" to HeadsetMic,
            "keyboard" to Keyboard,
            "lock" to Lock,
            "mic" to Mic,
            "mic_off" to MicOff,
            "notifications" to Notifications,
            "notifications_off" to NotificationsOff,
            "pause" to Pause,
            "person" to Person,
            "phone_forwarded" to PhoneForwarded,
            "radio_button_checked" to RadioButtonChecked,
            "refresh" to Refresh,
            "schedule" to Schedule,
            "search" to Search,
            "settings" to Settings,
            "volume_up" to VolumeUp,
            "wifi" to Wifi,
        )
    }

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = FillBrush,
                fillAlpha = 1f,
                stroke = null,
                strokeAlpha = 1f,
                strokeLineWidth = 1f,
                strokeLineCap = StrokeCap.Butt,
                strokeLineJoin = StrokeJoin.Miter,
                strokeLineMiter = 1f,
                pathFillType = PathFillType.NonZero,
                pathBuilder = block,
            )
        }.build()

    private fun PathBuilder.dot(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 2f * r, dy1 = 0f)
        arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -2f * r, dy1 = 0f)
        close()
    }
}
