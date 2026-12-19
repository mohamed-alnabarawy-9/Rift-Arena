package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.MovementMode
import com.example.data.model.WeaponsCatalog
import com.example.ui.components.TacticalAvatarBadge
import com.example.ui.components.TacticalPrimaryButton
import com.example.ui.components.parseSafeColor
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkEmerald
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TacticalGold
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("تعذر فتح تسجيل الدخول بدون سياق Activity")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("إعداد Google Sign-In مفقود: default_web_client_id")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("نوع بيانات الاعتماد غير مدعوم")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "فشل تسجيل الدخول")
        }
    }
}

fun signOutSafely(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthGateScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_arena),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(ObsidianBlack.copy(alpha = 0.90f), ObsidianBlack.copy(alpha = 0.55f), ObsidianBlack.copy(alpha = 0.92f))
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 32.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Branding Side — Large emblem with RIFT ARENA directly below
            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_art),
                    contentDescription = stringResource(id = R.string.app_name),
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(2.dp, TacticalGold, RoundedCornerShape(22.dp))
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(id = R.string.app_name),
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 34.sp,
                    letterSpacing = 2.sp,
                    color = TacticalGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(id = R.string.app_name_ar),
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "لعبة تصويب جماعية حقيقية بالكاميرا الخلفية داخل ساحة لعب آمنة، مع مزامنة فورية للغرف وجدران الثلج والطاقة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSilver,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FeatureBadge(Icons.Default.VerifiedUser, "حسابات فريدة")
                    FeatureBadge(Icons.Default.Shield, "ساحة GPS آمنة")
                }
            }

            Spacer(Modifier.width(24.dp))

            // Sign-In Card
            Surface(
                modifier = Modifier.weight(0.9f),
                color = CharcoalSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, TacticalGold.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "الدخول إلى ساحة العمليات",
                        style = MaterialTheme.typography.titleLarge,
                        color = TacticalGold
                    )
                    Text(
                        text = "سجّل الدخول عبر Google لربط حسابك السحابي وحجز اسم لاعب فريد في قاعدة البيانات، ثم اختر هويتك القتالية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSilver,
                        textAlign = TextAlign.Center
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DangerRed.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .border(1.dp, DangerRed, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                            Text(text = errorMsg ?: "", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                        }
                    }

                    Button(
                        onClick = {
                            isLoading = true
                            errorMsg = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMsg = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkEmerald,
                            contentColor = PureWhite
                        ),
                        border = BorderStroke(1.5.dp, TacticalGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = TacticalGold,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(id = R.string.sign_in_with_google),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Text(
                        text = stringResource(id = R.string.auth_limitation_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSilver,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GunmetalCard.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                            .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                            .testTag("auth_limitation_note")
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(
        modifier = Modifier
            .background(GunmetalCard.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = TacticalGold, modifier = Modifier.size(16.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = PureWhite)
    }
}

@Composable
fun RegisterProfileScreen(
    isBusy: Boolean,
    usernameError: String?,
    onRegister: (username: String, avatarId: String, frameId: String, nameColorHex: String, mode: MovementMode) -> Unit,
    onSignOut: () -> Unit,
    onClearError: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableStateOf(WeaponsCatalog.avatars.first().id) }
    var selectedFrame by remember { mutableStateOf(WeaponsCatalog.frames.first().id) }
    var selectedColor by remember { mutableStateOf("#D4AF37") }
    var movementMode by remember { mutableStateOf(MovementMode.REAL_MOVEMENT) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, CharcoalSurface)))
            .safeDrawingPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Preview Card
            Surface(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight(),
                color = GunmetalCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, TacticalGold.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("معاينة بطاقة المحارب", style = MaterialTheme.typography.titleMedium, color = TacticalGold)
                    Spacer(Modifier.height(14.dp))
                    TacticalAvatarBadge(avatarId = selectedAvatar, frameId = selectedFrame, size = 86.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = username.trim().ifBlank { "اسم اللاعب" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = parseSafeColor(selectedColor, TacticalGold)
                    )
                    Text(
                        text = "المستوى 1 • ${movementMode.labelAr}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSilver
                    )
                    Spacer(Modifier.height(18.dp))
                    TacticalPrimaryButton(
                        text = if (isBusy) "جاري الحجز..." else "إنشاء الحساب وحجز الاسم",
                        onClick = {
                            onRegister(username, selectedAvatar, selectedFrame, selectedColor, movementMode)
                        },
                        enabled = !isBusy && username.trim().length >= 2,
                        icon = Icons.Default.Badge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_submit_button")
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "تسجيل الخروج",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSilver,
                        modifier = Modifier
                            .clickable(onClick = onSignOut)
                            .padding(8.dp)
                    )
                }
            }

            // Form & Customization Options
            Surface(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight(),
                color = CharcoalSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SteelBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تسجيل حساب جديد — اسم فريد على مستوى اللعبة",
                        style = MaterialTheme.typography.titleLarge,
                        color = TacticalGold
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it.take(30)
                            if (usernameError != null) onClearError()
                        },
                        label = { Text("اسم اللاعب الفريد (2 - 30 حرفًا)") },
                        singleLine = true,
                        isError = usernameError != null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TacticalGold,
                            unfocusedBorderColor = SteelBorder,
                            focusedLabelColor = TacticalGold,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("username_input")
                    )

                    if (!usernameError.isNullOrBlank()) {
                        Text(
                            text = usernameError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DangerRed
                        )
                    }

                    Text("الصورة الشخصية", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WeaponsCatalog.avatars.forEach { av ->
                            TacticalAvatarBadge(
                                avatarId = av.id,
                                frameId = if (selectedAvatar == av.id) selectedFrame else "steel_matte",
                                size = 50.dp,
                                modifier = Modifier.clickable { selectedAvatar = av.id }
                            )
                        }
                    }

                    Text("لون الاسم والإطار", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeaponsCatalog.nameColors.forEach { (hex, label) ->
                            val c = parseSafeColor(hex)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (selectedColor == hex) 3.dp else 1.dp,
                                        color = if (selectedColor == hex) PureWhite else SteelBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        WeaponsCatalog.frames.take(4).forEach { fr ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GunmetalCard)
                                    .border(
                                        2.dp,
                                        if (selectedFrame == fr.id) fr.color else SteelBorder,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { selectedFrame = fr.id }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(fr.labelAr.removePrefix("إطار "), style = MaterialTheme.typography.labelSmall, color = fr.color)
                            }
                        }
                    }

                    Text("نمط الحركة الافتراضي", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MovementMode.entries.forEach { mode ->
                            val active = movementMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { movementMode = mode },
                                color = if (active) DarkEmerald else GunmetalCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.5.dp, if (active) TacticalGold else SteelBorder)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(mode.labelAr, style = MaterialTheme.typography.labelLarge, color = PureWhite)
                                    Text(mode.descAr, style = MaterialTheme.typography.labelSmall, color = MutedSilver, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
