package io.github.qinwuse.milinkbridge.app

import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.qinwuse.milinkbridge.data.BridgeContract
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Displays every SMS synced from iPhone, opened from the "来自iPhone的消息" entry in system SMS. */
class IphoneSmsActivity : ComponentActivity() {
    private var messages by mutableStateOf<List<IphoneSmsItem>>(emptyList())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            reload()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themeMode = getSharedPreferences("milinkbridge_ui", MODE_PRIVATE)
            .getString("theme_mode", "system") ?: "system"
        val mode = when (themeMode) {
            "light" -> ColorSchemeMode.Light
            "dark" -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
        reload()
        try {
            contentResolver.registerContentObserver(BridgeContract.URI_IPHONE_SMS, true, observer)
        } catch (_: Throwable) {
        }
        setContent {
            val controller = remember(themeMode) { ThemeController(mode) }
            MiuixTheme(controller = controller) {
                SystemBarsEffect(isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f)
                IphoneSmsScreen(
                    messages = messages,
                    onBack = { finish() },
                    onOpen = { openConversation(it) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onDestroy() {
        try {
            contentResolver.unregisterContentObserver(observer)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun reload() {
        val list = ArrayList<IphoneSmsItem>()
        try {
            contentResolver.query(
                BridgeContract.URI_IPHONE_SMS,
                null,
                null,
                null,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_ID)
                val addressIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_ADDRESS)
                val nameIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_NAME)
                val bodyIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_DATE)
                val threadIdx = cursor.getColumnIndexOrThrow(BridgeContract.COL_THREAD_ID)
                while (cursor.moveToNext()) {
                    list.add(
                        IphoneSmsItem(
                            id = cursor.getLong(idIdx),
                            address = cursor.getString(addressIdx) ?: "",
                            name = cursor.getString(nameIdx) ?: "",
                            body = cursor.getString(bodyIdx) ?: "",
                            date = cursor.getLong(dateIdx),
                            threadId = cursor.getLong(threadIdx),
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        mainHandler.post { messages = list }
    }

    private fun openConversation(item: IphoneSmsItem) {
        if (item.threadId > 0) {
            try {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("content://mms-sms/conversations/" + item.threadId)
                ).apply {
                    setPackage("com.android.mms")
                }
                startActivity(intent)
                return
            } catch (_: Throwable) {
            }
        }
        try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("sms:" + Uri.encode(item.address))
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(this, "无法打开信息应用", Toast.LENGTH_SHORT).show()
        }
    }
}

data class IphoneSmsItem(
    val id: Long,
    val address: String,
    val name: String,
    val body: String,
    val date: Long,
    val threadId: Long,
) {
    val title: String get() = name.ifBlank { address }
}

@Composable
private fun IphoneSmsScreen(
    messages: List<IphoneSmsItem>,
    onBack: () -> Unit,
    onOpen: (IphoneSmsItem) -> Unit,
) {
    val themeBackground = MiuixTheme.colorScheme.background
    val onSurface = MiuixTheme.colorScheme.onSurface
    val primary = MiuixTheme.colorScheme.primary
    val isDark = themeBackground.luminance() < 0.5f
    val background = if (isDark) Color.Black else Color.White
    val cardColor = if (isDark) Color(0xFF1C1C1E) else Color.White
    val secondaryText = onSurface.copy(alpha = 0.58f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "‹",
                    style = MiuixTheme.textStyles.title1.copy(fontSize = 34.sp),
                    color = onSurface,
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "来自iPhone",
                    style = MiuixTheme.textStyles.title1.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = onSurface,
                )
                Text(
                    text = if (messages.isEmpty()) "暂无消息" else "共${messages.size}条",
                    style = MiuixTheme.textStyles.footnote1.copy(fontSize = 12.sp),
                    color = secondaryText,
                )
            }
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "收到iPhone短信后会显示在这里",
                    style = MiuixTheme.textStyles.body2.copy(fontSize = 14.sp),
                    color = secondaryText,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { item ->
                    IphoneSmsCard(
                        item = item,
                        cardColor = cardColor,
                        onSurface = onSurface,
                        secondaryText = secondaryText,
                        primary = primary,
                        onClick = { onOpen(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun IphoneSmsCard(
    item: IphoneSmsItem,
    cardColor: Color,
    onSurface: Color,
    secondaryText: Color,
    primary: Color,
    onClick: () -> Unit,
) {
    val time = remember(item.date) {
        try {
            SimpleDateFormat("MM月dd日 HH:mm", Locale.getDefault()).format(Date(item.date))
        } catch (_: Throwable) {
            ""
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "iP",
                style = MiuixTheme.textStyles.footnote1.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title,
                    style = MiuixTheme.textStyles.body1.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = time,
                    style = MiuixTheme.textStyles.footnote2.copy(fontSize = 11.sp),
                    color = secondaryText,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.body,
                style = MiuixTheme.textStyles.body2.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
                color = onSurface.copy(alpha = 0.82f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.name.isNotBlank() && item.name != item.address) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.address,
                    style = MiuixTheme.textStyles.footnote2.copy(fontSize = 11.sp),
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SystemBarsEffect(isDark: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
}