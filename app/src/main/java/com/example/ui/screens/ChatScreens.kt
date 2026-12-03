package com.example.ui.screens

import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.i18n.placeLabel
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.SellerPreferencesStore
import com.example.data.model.ChatMessageDto
import com.example.data.model.OrderDto
import com.example.data.model.ProductDto
import com.example.data.model.ShopDto
import com.example.ui.ScreenDestination
import com.example.ui.SuqiViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalSuqiLanguage
import com.example.ui.i18n.localizedName
import com.example.ui.i18n.suqiStrings
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ChatListScreen(
    viewModel: SuqiViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val isOffline by viewModel.isOffline.collectAsState()
    var conversations by remember { mutableStateOf(viewModel.cachedBuyerConversations) }
    var isLoading by remember { mutableStateOf(conversations.isEmpty()) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        isLoading = conversations.isEmpty()
        val res = viewModel.repository.getChatConversations()
        if (res.success && res.data != null) {
            conversations = res.data
            viewModel.cachedBuyerConversations = res.data
        }
        isLoading = false
    }

    SuqiScreen(
        title = strings.buyer.messagesTitle,
        subtitle = strings.checkout.activeThreadsTemplate.format(conversations.size),
        onBackClick = { viewModel.goBack() },
        isOffline = isOffline,
        modifier = modifier
    ) { paddingValues ->
        if (isLoading) {
            SuqiSkeletonList(
                count = 4,
                modifier = Modifier
                    .padding(paddingValues)
                    .padding(top = 12.dp)
            )
        } else if (conversations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                SuqiEmptyState(
                    icon = LucideIcons.MessageCircle,
                    title = strings.buyer.noChatsTitle,
                    subtitle = strings.buyer.noChatsSub,
                    ctaText = strings.checkout.browseShopsBtn,
                    onCtaClick = { viewModel.navigate(ScreenDestination.Shops) },
                    testTag = "chat_list_empty"
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(conversations, key = { it.id }) { conv ->
                    SuqiSectionCard(
                        padding = 14.dp,
                        onClick = { viewModel.navigate(ScreenDestination.ChatThread(conv.shopId, conversationId = conv.conversationId)) },
                        modifier = Modifier.testTag("chat_thread_${conv.shopId}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = conv.shopName.take(2).uppercase(),
                                    fontFamily = SuqiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = SuqiPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = conv.shopName,
                                        fontFamily = SuqiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = colors.primaryText
                                    )
                                    Text(
                                        text = conv.timestamp,
                                        fontFamily = SuqiFontFamily,
                                        fontSize = 11.sp,
                                        color = colors.mutedText
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (conv.imageUrl.isNotBlank() && conv.message.isBlank()) strings.checkout.photoAttachmentLabel else conv.message,
                                        fontFamily = SuqiFontFamily,
                                        fontSize = 13.sp,
                                        color = colors.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!conv.isRead) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(SuqiPrimary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    shopId: String,
    productContextName: String? = null,
    productContextPrice: String? = null,
    productContextImage: String? = null,
    conversationId: String? = null,
    viewModel: SuqiViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefsStore = remember(context) { SellerPreferencesStore(context) }
    val coroutineScope = rememberCoroutineScope()
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val work = strings.sellerWork
    val lang = LocalSuqiLanguage.current
    val isOffline by viewModel.isOffline.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val activeRole by viewModel.activeRole.collectAsState()
    val isSellerThread = activeRole == "SELLER" || (!currentUser?.shopId.isNullOrBlank() && currentUser?.shopId == shopId)

    var messages by remember { mutableStateOf<List<ChatMessageDto>>(emptyList()) }
    var inputMessage by remember { mutableStateOf("") }
    var shopTitle by remember { mutableStateOf(strings.checkout.shopStorefrontTitle) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }

    var allProducts by remember { mutableStateOf<List<ProductDto>>(emptyList()) }
    var allShops by remember { mutableStateOf<List<ShopDto>>(emptyList()) }
    var attachableOrders by remember { mutableStateOf<List<OrderDto>>(emptyList()) }
    var showProductPicker by remember { mutableStateOf(false) }
    var showShopPicker by remember { mutableStateOf(false) }
    var showOrderPicker by remember { mutableStateOf(false) }

    val defaultQuickReplies = listOf(work.quickReplyDefault1, work.quickReplyDefault2, work.quickReplyDefault3)
    var quickReplies by remember(lang) { mutableStateOf(prefsStore.loadQuickReplies(defaultQuickReplies)) }
    var showQuickReplyEditor by remember { mutableStateOf(false) }
    var newQuickReplyInput by remember { mutableStateOf("") }

    // Pending attachments to embed in the next sent message
    var pendingProductName by remember { mutableStateOf(productContextName) }
    var pendingProductPrice by remember { mutableStateOf(productContextPrice) }
    var pendingProductImage by remember { mutableStateOf(productContextImage) }
    var pendingOrderRef by remember { mutableStateOf<String?>(null) }
    var pendingOrderStatus by remember { mutableStateOf<String?>(null) }
    var pendingOrderTotal by remember { mutableStateOf<String?>(null) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var productSearchQuery by remember { mutableStateOf("") }
    var shopSearchQuery by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
            viewModel.showToast(strings.checkout.photoAttachmentLabel)
        }
    }

    val emojiList = remember {
        listOf(
            "😀", "😂", "😊", "😍", "🥰", "😎", "🤔", "😢", "😭", "👍",
            "👎", "🙏", "👏", "🔥", "❤️", "🧡", "✅", "🎉", "🚚", "📦",
            "💬", "📍", "⭐", "💯", "🙌", "🤝", "👋", "😅", "🙂", "😉"
        )
    }

    fun loadMessages() {
        coroutineScope.launch {
            val res = viewModel.repository.getChatMessages(shopId, conversationId)
            if (res.success && res.data != null) {
                messages = res.data
                if (res.data.isNotEmpty()) {
                    shopTitle = res.data.first().shopName
                }
            }
        }
    }

    LaunchedEffect(shopId, conversationId, isSellerThread) {
        viewModel.repository.markChatConversationRead(shopId, true, conversationId)
        val shopDetail = viewModel.repository.getShopDetails(shopId)
        if (shopDetail.success && shopDetail.data != null) {
            shopTitle = shopDetail.data.name
        }
        loadMessages()
        val prodRes = viewModel.repository.getProducts()
        if (prodRes.success && prodRes.data != null) allProducts = prodRes.data
        val shopRes = viewModel.repository.getShops()
        if (shopRes.success && shopRes.data != null) allShops = shopRes.data
        val ordersRes = if (isSellerThread) viewModel.repository.getSellerOrders() else viewModel.repository.getOrders()
        if (ordersRes.success && ordersRes.data != null) attachableOrders = ordersRes.data
    }

    SuqiScreen(
        title = shopTitle,
        subtitle = if (isOffline) strings.offlineBannerTitle else "${strings.verifiedLabel} · ${strings.common.openNowLabel}",
        onBackClick = { viewModel.goBack() },
        isOffline = isOffline,
        headerActions = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.secondaryBackground)
                    .clickable { viewModel.navigate(ScreenDestination.ShopStorefront(shopId)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = LucideIcons.Store,
                    contentDescription = strings.visitShop,
                    tint = colors.primaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        bottomBar = {
            Surface(
                color = colors.cardBackground,
                shadowElevation = 8.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Seller quick reply templates bar
                    if (isSellerThread) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("quick_replies_bar")
                        ) {
                            items(quickReplies) { reply ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.secondaryBackground)
                                        .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                                        .clickable {
                                            inputMessage = if (inputMessage.isBlank()) reply else "$inputMessage $reply"
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = reply,
                                        fontFamily = SuqiFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = colors.primaryText,
                                        maxLines = 1
                                    )
                                }
                            }
                            item {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.primaryTint)
                                        .clickable { showQuickReplyEditor = true }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("edit_quick_replies_btn")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(LucideIcons.Pencil, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(12.dp))
                                        Text(
                                            text = work.editQuickRepliesBtn,
                                            fontFamily = SuqiFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = SuqiPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quick mention toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.checkout.addQuickAttachLabel,
                            fontFamily = SuqiFontFamily,
                            fontSize = 11.sp,
                            color = colors.secondaryText,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(SuqiPrimaryTint)
                                .clickable { showProductPicker = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = LucideIcons.ShoppingBag, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = strings.checkout.attachProductTag, fontFamily = SuqiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = SuqiPrimary)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.secondaryBackground)
                                .clickable { showShopPicker = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = LucideIcons.Store, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = strings.checkout.attachShopTag, fontFamily = SuqiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = colors.primaryText)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.secondaryBackground)
                                .clickable { showOrderPicker = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("chat_attach_order_btn")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = LucideIcons.Receipt, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = work.attachOrderTag, fontFamily = SuqiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = colors.primaryText)
                            }
                        }
                    }

                    // Pending attachments preview
                    if (pendingProductName != null || pendingPhotoUri != null || pendingOrderRef != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (pendingProductName != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SuqiPrimaryTint)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(imageVector = LucideIcons.ShoppingBag, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = pendingProductName.orEmpty(),
                                        fontFamily = SuqiFontFamily,
                                        fontSize = 12.sp,
                                        color = SuqiPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.widthIn(max = 120.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        LucideIcons.X,
                                        contentDescription = strings.common.removeLabel,
                                        tint = SuqiPrimary,
                                        modifier = Modifier.minimumInteractiveComponentSize().size(14.dp).clickable {
                                            pendingProductName = null
                                            pendingProductPrice = null
                                            pendingProductImage = null
                                        }
                                    )
                                }
                            }
                            if (pendingOrderRef != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.primaryTint)
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(imageVector = LucideIcons.Receipt, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "#${pendingOrderRef.orEmpty()}",
                                        fontFamily = SuqiFontFamily,
                                        fontSize = 12.sp,
                                        color = SuqiPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.widthIn(max = 120.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        LucideIcons.X,
                                        contentDescription = strings.common.removeLabel,
                                        tint = SuqiPrimary,
                                        modifier = Modifier.minimumInteractiveComponentSize().size(14.dp).clickable {
                                            pendingOrderRef = null
                                            pendingOrderStatus = null
                                            pendingOrderTotal = null
                                        }
                                    )
                                }
                            }
                            if (pendingPhotoUri != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.secondaryBackground)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    AsyncImage(
                                        model = pendingPhotoUri,
                                        contentDescription = strings.checkout.photoAttachmentLabel,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = strings.checkout.attachPhotoTag, fontFamily = SuqiFontFamily, fontSize = 12.sp, color = colors.primaryText)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        LucideIcons.X,
                                        contentDescription = strings.common.removeImageDesc,
                                        tint = colors.mutedText,
                                        modifier = Modifier.minimumInteractiveComponentSize().size(16.dp).clickable { pendingPhotoUri = null }
                                    )
                                }
                            }
                        }
                    }

                    // Input row: + | multi-line field | emoji | send
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryBackground)
                                .testTag("chat_attach_photo_button")
                        ) {
                            Icon(LucideIcons.Plus, contentDescription = strings.buyer.attachPhotoDesc, tint = colors.primaryText)
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        OutlinedTextField(
                            value = inputMessage,
                            onValueChange = { inputMessage = it },
                            placeholder = {
                                Text(
                                    text = strings.buyer.typeMessageHint,
                                    color = colors.mutedText,
                                    fontFamily = SuqiFontFamily,
                                    fontSize = 14.sp
                                )
                            },
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.secondaryBackground,
                                unfocusedContainerColor = colors.secondaryBackground,
                                focusedBorderColor = SuqiPrimary.copy(alpha = 0.5f),
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = colors.primaryText,
                                unfocusedTextColor = colors.primaryText
                            ),
                            minLines = 1,
                            maxLines = 5,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp, max = 120.dp)
                                .testTag("chat_message_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        IconButton(
                            onClick = { showEmojiPicker = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(LucideIcons.Smile, contentDescription = strings.checkout.emojiTitle, tint = colors.secondaryText)
                        }

                        IconButton(
                            onClick = {
                                viewModel.requireSignedInOrPrompt(strings.buyer.sendDesc.lowercase()) {
                                    if (inputMessage.isNotBlank() || pendingProductName != null || pendingPhotoUri != null || pendingOrderRef != null) {
                                        val text = inputMessage.trim().ifBlank {
                                            when {
                                                pendingPhotoUri != null -> strings.checkout.sentPhotoMsg
                                                !pendingOrderRef.isNullOrBlank() -> "${work.orderContextPrefix} #$pendingOrderRef"
                                                else -> ""
                                            }
                                        }
                                        val photoString = pendingPhotoUri?.toString() ?: ""
                                        val prodName = pendingProductName ?: ""
                                        val prodPrice = pendingProductPrice ?: ""
                                        val prodImg = pendingProductImage ?: ""
                                        val ordRef = pendingOrderRef ?: ""
                                        val ordStatus = pendingOrderStatus ?: ""
                                        val ordTotal = pendingOrderTotal ?: ""
                                        val threadCat = if (ordRef.isNotBlank()) "ORDER" else "QUESTION"
                                        inputMessage = ""
                                        coroutineScope.launch {
                                            val payload = buildMap<String, Any> {
                                                put("senderType", if (isSellerThread) "SHOP" else "CUSTOMER")
                                                put("message", text)
                                                put("productContextName", prodName)
                                                put("productContextPrice", prodPrice)
                                                put("productContextImage", prodImg)
                                                put("imageUrl", photoString)
                                                put("orderContextRef", ordRef)
                                                put("orderContextStatus", ordStatus)
                                                put("orderContextTotal", ordTotal)
                                                put("threadCategory", threadCat)
                                                if (!conversationId.isNullOrBlank()) {
                                                    put("conversationId", conversationId)
                                                }
                                            }
                                            viewModel.repository.sendChatMessage(
                                                shopId = shopId,
                                                messageData = payload
                                            )
                                            pendingProductName = null
                                            pendingProductPrice = null
                                            pendingProductImage = null
                                            pendingPhotoUri = null
                                            pendingOrderRef = null
                                            pendingOrderStatus = null
                                            pendingOrderTotal = null
                                            loadMessages()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(SuqiPrimary)
                                .testTag("chat_send_button")
                        ) {
                            Icon(LucideIcons.Send, contentDescription = strings.buyer.sendDesc, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        modifier = modifier
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp)
        ) {
            // Product Context Card (Mockup 4 & Checklist 24)
            if (productContextName != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.secondaryBackground),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (productContextImage != null) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(colors.cardBackground)
                                ) {
                                    AsyncImage(model = productContextImage, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column {
                                Text(text = productContextName, fontFamily = SuqiFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.primaryText)
                                if (productContextPrice != null) {
                                    Text(text = productContextPrice, fontFamily = SuqiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SuqiPrimary)
                                }
                            }
                        }
                    }
                }
            }

            items(messages) { msg ->
                val isOutgoing = if (isSellerThread) msg.senderType == "SHOP" else msg.senderType == "CUSTOMER"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (isOutgoing) 18.dp else 4.dp,
                                    bottomEnd = if (isOutgoing) 4.dp else 18.dp
                                )
                            )
                            .background(if (isOutgoing) SuqiPrimary else colors.cardBackground)
                            .then(
                                if (!isOutgoing) Modifier.border(1.dp, colors.border, RoundedCornerShape(
                                    topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp
                                )) else Modifier
                            )
                            .padding(12.dp)
                    ) {
                        Column {
                            val ctxName = msg.productContextName?.takeIf { it.isNotBlank() }
                            val ctxPrice = msg.productContextPrice?.takeIf { it.isNotBlank() }
                            val ctxImage = msg.productContextImage?.takeIf { it.isNotBlank() }
                            val suppressKeys = buildSet {
                                if (ctxName != null) {
                                    add(ctxName.lowercase())
                                    allProducts.firstOrNull {
                                        it.name.equals(ctxName, ignoreCase = true) ||
                                            it.name.contains(ctxName, ignoreCase = true)
                                    }?.id?.lowercase()?.let { add(it) }
                                }
                            }
                            // Strip structured #[Name:id] tokens for products already in productContext
                            val displayText = if (ctxName != null) {
                                // Remove structured product mentions already shown as productContext card
                                val mentionPattern = Regex("""#\[[^\]]+\]""")
                                msg.message.replace(mentionPattern, "").trim()
                            } else msg.message

                            if (msg.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = msg.imageUrl,
                                    contentDescription = strings.checkout.photoAttachmentLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.secondaryBackground)
                                        .clickable { previewImageUrl = msg.imageUrl }
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            ChatBubbleMessageContent(
                                text = displayText,
                                isCustomer = isOutgoing,
                                allProducts = allProducts,
                                allShops = allShops,
                                onNavigateToProduct = { pId ->
                                    viewModel.navigate(ScreenDestination.ProductDetails(pId))
                                },
                                onNavigateToShop = { sId ->
                                    viewModel.navigate(ScreenDestination.ShopStorefront(sId))
                                },
                                suppressProductKeys = suppressKeys
                            )

                            if (ctxName != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val matched = allProducts.firstOrNull {
                                    it.name.equals(ctxName, ignoreCase = true) ||
                                        it.localizedName(lang).equals(ctxName, ignoreCase = true) ||
                                        it.name.contains(ctxName, ignoreCase = true)
                                }
                                ChatEmbeddedProductCard(
                                    name = matched?.localizedName(lang) ?: ctxName,
                                    price = ctxPrice ?: matched?.let { formatEtb(it.price) },
                                    imageUrl = ctxImage ?: matched?.primaryImageUrl,
                                    isOnPrimary = isOutgoing,
                                    onClick = {
                                        val id = matched?.id
                                        if (id != null) {
                                            viewModel.navigate(ScreenDestination.ProductDetails(id))
                                        }
                                    }
                                )
                            }

                            val ordRef = msg.orderContextRef?.takeIf { it.isNotBlank() }
                            if (ordRef != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                val matchedOrder = attachableOrders.firstOrNull { it.orderReference.equals(ordRef, ignoreCase = true) }
                                ChatEmbeddedOrderCard(
                                    orderRef = ordRef,
                                    status = msg.orderContextStatus.orEmpty().ifBlank { matchedOrder?.orderStatus.orEmpty() },
                                    total = msg.orderContextTotal.orEmpty().ifBlank { matchedOrder?.let { formatEtb(it.totalAmount) }.orEmpty() },
                                    isOnPrimary = isOutgoing,
                                    onClick = {
                                        if (matchedOrder != null) {
                                            if (isSellerThread) {
                                                viewModel.navigate(ScreenDestination.SellerOrderDetail(matchedOrder.id))
                                            } else {
                                                viewModel.navigate(ScreenDestination.OrderDetails(matchedOrder.id))
                                            }
                                        }
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = msg.timestamp,
                                fontFamily = SuqiFontFamily,
                                fontSize = 10.sp,
                                color = if (isOutgoing) Color.White.copy(alpha = 0.7f) else colors.mutedText,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }
    }

    if (previewImageUrl != null) {
        Dialog(
            onDismissRequest = { previewImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewImageUrl = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = previewImageUrl,
                    contentDescription = strings.checkout.photoAttachmentLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { previewImageUrl = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f))
                ) {
                    Icon(LucideIcons.X, contentDescription = strings.common.closeViewerDesc, tint = Color.White)
                }
            }
        }
    }


    // Product picker with search
    if (showProductPicker) {
        ModalBottomSheet(
            onDismissRequest = {
                showProductPicker = false
                productSearchQuery = ""
            },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            val filteredProducts = remember(allProducts, productSearchQuery, lang) {
                val q = productSearchQuery.trim()
                if (q.isEmpty()) allProducts
                else allProducts.filter {
                    it.localizedName(lang).contains(q, ignoreCase = true) ||
                        it.name.contains(q, ignoreCase = true) ||
                        it.shopName.contains(q, ignoreCase = true) ||
                        it.categoryId.contains(q, ignoreCase = true)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = strings.checkout.selectProductTitle,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.primaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = productSearchQuery,
                    onValueChange = { productSearchQuery = it },
                    placeholder = { Text(text = strings.checkout.searchProductsHint, color = colors.mutedText) },
                    leadingIcon = {
                        Icon(imageVector = LucideIcons.Search, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (productSearchQuery.isNotBlank()) {
                            IconButton(onClick = { productSearchQuery = "" }) {
                                Icon(imageVector = LucideIcons.X, contentDescription = strings.common.clearSearchDesc, tint = colors.mutedText, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.secondaryBackground,
                        unfocusedContainerColor = colors.secondaryBackground,
                        focusedBorderColor = SuqiPrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.primaryText,
                        unfocusedTextColor = colors.primaryText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = String.format(strings.buyer.productsCountTemplate, filteredProducts.size),
                    fontFamily = SuqiFontFamily,
                    fontSize = 12.sp,
                    color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    if (filteredProducts.isEmpty()) {
                        item {
                            Text(
                                text = strings.buyer.noMatchingProducts,
                                fontFamily = SuqiFontFamily,
                                color = colors.secondaryText,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                    items(filteredProducts, key = { it.id }) { productItem ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    pendingProductName = productItem.localizedName(lang)
                                    pendingProductPrice = formatEtb(productItem.price)
                                    pendingProductImage = productItem.primaryImageUrl
                                    productSearchQuery = ""
                                    showProductPicker = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            AsyncImage(
                                model = productItem.primaryImageUrl,
                                contentDescription = productItem.localizedName(lang),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.secondaryBackground)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                Text(
                                    text = productItem.localizedName(lang),
                                    fontFamily = SuqiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = colors.primaryText,
                                    maxLines = 1
                                )
                                Text(
                                    text = productItem.shopName,
                                    fontFamily = SuqiFontFamily,
                                    fontSize = 12.sp,
                                    color = colors.mutedText
                                )
                            }
                            Text(
                                text = formatEtb(productItem.price),
                                fontFamily = SuqiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = SuqiPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

        if (showShopPicker) {
        ModalBottomSheet(
            onDismissRequest = {
                showShopPicker = false
                shopSearchQuery = ""
            },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            val filteredShops = remember(allShops, shopSearchQuery) {
                val q = shopSearchQuery.trim()
                if (q.isEmpty()) allShops
                else allShops.filter {
                    it.name.contains(q, ignoreCase = true) ||
                        it.city.contains(q, ignoreCase = true) ||
                        it.category.contains(q, ignoreCase = true)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = strings.checkout.selectShopTitle,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.primaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = shopSearchQuery,
                    onValueChange = { shopSearchQuery = it },
                    placeholder = { Text(text = strings.buyer.searchShopsHint, color = colors.mutedText) },
                    leadingIcon = {
                        Icon(imageVector = LucideIcons.Search, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (shopSearchQuery.isNotBlank()) {
                            IconButton(onClick = { shopSearchQuery = "" }) {
                                Icon(imageVector = LucideIcons.X, contentDescription = strings.common.clearSearchDesc, tint = colors.mutedText, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.secondaryBackground,
                        unfocusedContainerColor = colors.secondaryBackground,
                        focusedBorderColor = SuqiPrimary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.primaryText,
                        unfocusedTextColor = colors.primaryText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${filteredShops.size} ${strings.shopsTab}",
                    fontFamily = SuqiFontFamily,
                    fontSize = 12.sp,
                    color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    if (filteredShops.isEmpty()) {
                        item {
                            Text(
                                text = strings.buyer.noMatchingShops,
                                fontFamily = SuqiFontFamily,
                                color = colors.secondaryText,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                    items(filteredShops, key = { it.id }) { shop ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    inputMessage = "$inputMessage @[${shop.name}:${shop.id}] ".trimStart()
                                    shopSearchQuery = ""
                                    showShopPicker = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            AsyncImage(
                                model = shop.logoUrl.ifBlank { shop.coverUrl },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.secondaryBackground)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shop.name,
                                    fontFamily = SuqiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = colors.primaryText
                                )
                                Text(
                                    text = "${placeLabel(shop.city)} · ${shop.category}",
                                    fontFamily = SuqiFontFamily,
                                    fontSize = 12.sp,
                                    color = colors.mutedText
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Emoji picker sheet
    if (showEmojiPicker) {
        ModalBottomSheet(
            onDismissRequest = { showEmojiPicker = false },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = strings.checkout.emojiTitle,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.primaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                // 6-column grid
                val rows = emojiList.chunked(6)
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 28.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        inputMessage += emoji
                                        showEmojiPicker = false
                                    }
                                    .padding(10.dp)
                            )
                        }
                        // pad incomplete row
                        repeat(6 - row.size) {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Order picker sheet
    if (showOrderPicker) {
        ModalBottomSheet(
            onDismissRequest = { showOrderPicker = false },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = work.selectOrderTitle,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.primaryText
                )
                Spacer(Modifier.height(10.dp))
                if (attachableOrders.isEmpty()) {
                    Text(
                        text = work.noOrdersToAttach,
                        fontFamily = SuqiFontFamily,
                        fontSize = 13.sp,
                        color = colors.secondaryText,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(attachableOrders, key = { it.id }) { order ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.secondaryBackground)
                                    .clickable {
                                        pendingOrderRef = order.orderReference
                                        pendingOrderStatus = order.orderStatus
                                        pendingOrderTotal = formatEtb(order.totalAmount)
                                        showOrderPicker = false
                                    }
                                    .padding(12.dp)
                            ) {
                                Icon(LucideIcons.Receipt, contentDescription = null, tint = SuqiPrimary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${work.orderContextPrefix} #${order.orderReference}",
                                        fontFamily = SuqiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = colors.primaryText
                                    )
                                    Text(
                                        text = "${order.customerName} · ${order.orderStatus}",
                                        fontFamily = SuqiFontFamily,
                                        fontSize = 12.sp,
                                        color = colors.secondaryText
                                    )
                                }
                                Text(
                                    text = formatEtb(order.totalAmount),
                                    fontFamily = SuqiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = SuqiPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Quick reply template customizer sheet
    if (showQuickReplyEditor) {
        ModalBottomSheet(
            onDismissRequest = { showQuickReplyEditor = false },
            containerColor = colors.cardBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = work.quickRepliesTitle,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = colors.primaryText
                )
                quickReplies.forEachIndexed { idx, tpl ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondaryBackground)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = tpl,
                            fontFamily = SuqiFontFamily,
                            fontSize = 13.sp,
                            color = colors.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val next = quickReplies.toMutableList().apply { removeAt(idx) }
                                quickReplies = next
                                prefsStore.saveQuickReplies(next)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(LucideIcons.Trash2, contentDescription = strings.deleteLabel, tint = SuqiError, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SuqiTextField(
                        value = newQuickReplyInput,
                        onValueChange = { newQuickReplyInput = it },
                        label = "",
                        placeholder = work.addQuickReplyHint,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val trimmed = newQuickReplyInput.trim()
                            if (trimmed.isNotBlank()) {
                                val next = (quickReplies + trimmed).distinct()
                                quickReplies = next
                                prefsStore.saveQuickReplies(next)
                                newQuickReplyInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuqiPrimary),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.common.addLabel, color = Color.White)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

}

/**
 * Parses and renders message text with interactive #product and @shop mention chips.
 */
@Composable
private fun ChatBubbleMessageContent(
    text: String,
    isCustomer: Boolean,
    allProducts: List<ProductDto>,
    allShops: List<ShopDto>,
    onNavigateToProduct: (String) -> Unit,
    onNavigateToShop: (String) -> Unit,
    /** Product names/ids already shown via productContext — skip duplicate cards */
    suppressProductKeys: Set<String> = emptySet()
) {
    val colors = LocalSuqiColors.current
    val lang = LocalSuqiLanguage.current
    // Regex matching #[Title:id] or @[Title:id] or simple #Word or @Word
    val structuredMentionRegex = Regex("""([#@])\[([^:]+):([^\]]+)\]""")

    val matches = structuredMentionRegex.findAll(text).toList()

    if (matches.isEmpty()) {
        // Plain text or manual hashtag/mention check
        val manualTokens = text.split(" ")
        val hasManualMention = manualTokens.any { it.startsWith("#") || it.startsWith("@") }

        if (!hasManualMention) {
            Text(
                text = text,
                fontFamily = SuqiFontFamily,
                fontSize = 14.sp,
                color = if (isCustomer) Color.White else colors.primaryText
            )
        } else {
            Column {
                Text(
                    text = text,
                    fontFamily = SuqiFontFamily,
                    fontSize = 14.sp,
                    color = if (isCustomer) Color.White else colors.primaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                // Render chips for manual #tags and @tags
                manualTokens.forEach { token ->
                    if (token.startsWith("#") && token.length > 1) {
                        val name = token.removePrefix("#")
                        if (name.lowercase() in suppressProductKeys) return@forEach
                        val prod = allProducts.firstOrNull {
                            it.name.contains(name, ignoreCase = true) ||
                                it.localizedName(lang).contains(name, ignoreCase = true) ||
                                it.id.equals(name, ignoreCase = true)
                        }
                        if (prod != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            ChatEmbeddedProductCard(
                                name = prod.localizedName(lang),
                                price = formatEtb(prod.price),
                                imageUrl = prod.primaryImageUrl,
                                isOnPrimary = isCustomer,
                                onClick = { onNavigateToProduct(prod.id) }
                            )
                        }
                    } else if (token.startsWith("@") && token.length > 1) {
                        val name = token.removePrefix("@")
                        val shop = allShops.firstOrNull {
                            it.name.contains(name, ignoreCase = true) || it.id.equals(name, ignoreCase = true)
                        }
                        if (shop != null) {
                            MentionChip(
                                type = "shop",
                                label = shop.name,
                                onClick = { onNavigateToShop(shop.id) },
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    } else {
        // Render cleaned text + interactive chips
        var cleanedText = text
        matches.forEach { match ->
            // Remove structured tokens from body text; products render as cards below
            cleanedText = cleanedText.replace(match.value, "").trim()
        }

        Column {
            if (cleanedText.isNotBlank()) {
                Text(
                    text = cleanedText,
                    fontFamily = SuqiFontFamily,
                    fontSize = 14.sp,
                    color = if (isCustomer) Color.White else colors.primaryText
                )
            }
            matches.forEach { match ->
                val isProduct = match.groupValues[1] == "#"
                val label = match.groupValues[2]
                val id = match.groupValues[3]
                if (isProduct) {
                    val keyMatch = label.lowercase() in suppressProductKeys || id.lowercase() in suppressProductKeys
                    if (keyMatch) return@forEach // already shown as productContext card
                    val prod = allProducts.firstOrNull { it.id == id }
                        ?: allProducts.firstOrNull { it.name.equals(label, ignoreCase = true) || it.localizedName(lang).equals(label, ignoreCase = true) }
                    Spacer(modifier = Modifier.height(8.dp))
                    ChatEmbeddedProductCard(
                        name = prod?.localizedName(lang) ?: label,
                        price = prod?.let { formatEtb(it.price) },
                        imageUrl = prod?.primaryImageUrl,
                        isOnPrimary = isCustomer,
                        onClick = { onNavigateToProduct(id) }
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    MentionChip(
                        type = "shop",
                        label = label,
                        onClick = { onNavigateToShop(id) },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Embedded product card inside a chat bubble (image + name + price + chevron).
 * Matches the in-chat product mention mockup.
 */
@Composable
private fun ChatEmbeddedProductCard(
    name: String,
    price: String?,
    imageUrl: String?,
    isOnPrimary: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSuqiColors.current
    val cardBg = if (isOnPrimary) Color.White.copy(alpha = 0.18f) else colors.secondaryBackground
    val titleColor = if (isOnPrimary) Color.White else colors.primaryText
    val priceColor = if (isOnPrimary) Color.White else SuqiPrimary
    val chevronColor = if (isOnPrimary) Color.White.copy(alpha = 0.85f) else colors.mutedText

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isOnPrimary) Color.White.copy(alpha = 0.2f) else colors.cardBackground)
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    LucideIcons.ShoppingBag,
                    contentDescription = null,
                    tint = if (isOnPrimary) Color.White else SuqiPrimary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                fontFamily = SuqiFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = titleColor,
                maxLines = 2
            )
            if (!price.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = price,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = priceColor
                )
            }
        }
        Icon(
            LucideIcons.ChevronRight,
            contentDescription = null,
            tint = chevronColor,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ChatEmbeddedOrderCard(
    orderRef: String,
    status: String,
    total: String,
    isOnPrimary: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val work = strings.sellerWork
    val cardBg = if (isOnPrimary) Color.White.copy(alpha = 0.18f) else colors.secondaryBackground
    val titleColor = if (isOnPrimary) Color.White else colors.primaryText
    val accentColor = if (isOnPrimary) Color.White.copy(alpha = 0.9f) else SuqiPrimary
    val chevronColor = if (isOnPrimary) Color.White.copy(alpha = 0.85f) else colors.mutedText

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("chat_order_card_$orderRef")
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isOnPrimary) Color.White.copy(alpha = 0.2f) else colors.primaryTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(LucideIcons.Receipt, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${work.orderContextPrefix} #$orderRef",
                fontFamily = SuqiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = titleColor
            )
            val detailLine = listOf(status, total).filter { it.isNotBlank() }.joinToString(" · ")
            if (detailLine.isNotBlank()) {
                Text(
                    text = detailLine,
                    fontFamily = SuqiFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = accentColor
                )
            }
        }
        Icon(LucideIcons.ChevronRight, contentDescription = null, tint = chevronColor, modifier = Modifier.size(18.dp))
    }
}
