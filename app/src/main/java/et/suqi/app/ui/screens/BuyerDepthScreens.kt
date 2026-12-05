package et.suqi.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import et.suqi.app.ui.theme.SuqiImageBackdrop
import et.suqi.app.ui.theme.SuqiSuccess
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import et.suqi.app.data.model.ProductDto
import et.suqi.app.data.model.PromoCodeDto
import et.suqi.app.data.model.ShopDto
import et.suqi.app.ui.ScreenDestination
import et.suqi.app.ui.SuqiViewModel
import et.suqi.app.ui.components.SuqiButton
import et.suqi.app.ui.components.SuqiCouponTicket
import et.suqi.app.ui.components.SuqiEmptyState
import et.suqi.app.ui.components.SuqiMaxContentWidth
import et.suqi.app.ui.components.SuqiProductCard
import et.suqi.app.ui.components.SuqiScreen
import et.suqi.app.ui.components.SuqiSectionCard
import et.suqi.app.ui.components.SuqiSkeletonList
import et.suqi.app.ui.components.SuqiTextField
import et.suqi.app.ui.components.formatEtb
import et.suqi.app.ui.components.suqiGridColumns
import et.suqi.app.ui.i18n.LocalSuqiLanguage
import et.suqi.app.ui.i18n.localizedName
import et.suqi.app.ui.i18n.suqiStrings
import et.suqi.app.ui.theme.LocalSuqiColors
import et.suqi.app.ui.theme.LucideIcons
import et.suqi.app.ui.theme.SuqiError
import et.suqi.app.ui.theme.SuqiFontFamily
import et.suqi.app.ui.theme.SuqiPrimary
import kotlinx.coroutines.launch

// ==========================================
// B-13 (P3): Wishlist 2.0 (wired to real wishlisted products + Move to Cart + Remove)
// ==========================================
@Composable
fun BuyerWishlistScreen(
    viewModel: SuqiViewModel,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val p6 = strings.admin6
    val lang = LocalSuqiLanguage.current
    val isOffline by viewModel.isOffline.collectAsState()
    var wishlisted by remember { mutableStateOf<List<ProductDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun loadWishlist() {
        coroutineScope.launch {
            val res = viewModel.repository.getProducts()
            if (res.success && res.data != null) {
                wishlisted = res.data.filter { it.isWishlisted }
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadWishlist() }

    SuqiScreen(
        title = strings.wishlistTitle,
        subtitle = "${wishlisted.size}",
        onBackClick = { viewModel.goBack() },
        isOffline = isOffline,
        modifier = modifier
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (isLoading && wishlisted.isEmpty()) {
                SuqiSkeletonList(count = 3, modifier = Modifier.padding(16.dp))
            } else if (wishlisted.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SuqiEmptyState(
                        icon = LucideIcons.Heart,
                        title = strings.wishlistTitle,
                        subtitle = p6.wishlistEmptySub,
                        testTag = "wishlist_empty"
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = suqiGridColumns(maxWidth)
                    val rows = wishlisted.chunked(columns)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(rows, key = { chunk -> "wl_${chunk.joinToString("_") { it.id }}" }) { chunk ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                chunk.forEach { product ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        SuqiSectionCard(
                                            padding = 12.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("wishlist_item_${product.id}")
                                        ) {
                                            SuqiProductCard(
                                                product = product,
                                                onClick = { viewModel.navigate(ScreenDestination.ProductDetails(product.id)) },
                                                onAddToCart = { viewModel.quickAddToCart(product) },
                                                onShopClick = { viewModel.navigate(ScreenDestination.ShopStorefront(product.shopId)) },
                                                onToggleWishlist = {
                                                    coroutineScope.launch {
                                                        viewModel.repository.toggleWishlist(product.id)
                                                        loadWishlist()
                                                    }
                                                }
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                SuqiButton(
                                                    text = p6.wishlistMoveToCartBtn,
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            val res = viewModel.repository.changeCartLine(product.id, 1)
                                                            if (res.success) {
                                                                viewModel.showToast(strings.addedToCart)
                                                            } else {
                                                                viewModel.showToast(res.message ?: strings.common.failedToAddToast)
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("wishlist_move_to_cart_${product.id}"),
                                                    isPrimary = false
                                                )
                                                IconButton(
                                                    onClick = {
                                                        coroutineScope.launch {
                                                            viewModel.repository.toggleWishlist(product.id)
                                                            loadWishlist()
                                                            viewModel.showToast(strings.common.doneLabel)
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("wishlist_remove_${product.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = LucideIcons.Trash2,
                                                        contentDescription = "${strings.deleteLabel} ${product.localizedName(lang)}",
                                                        tint = SuqiError,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                repeat(columns - chunk.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// B-15 (P3): Coupons & wallet (real repository promos across active shops)
// ==========================================
data class ShopPromoEntry(
    val shop: ShopDto,
    val promo: PromoCodeDto
)

@Composable
fun BuyerCouponsScreen(
    viewModel: SuqiViewModel,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val p6 = strings.admin6
    val isOffline by viewModel.isOffline.collectAsState()
    var couponCode by remember { mutableStateOf("") }
    var promos by remember { mutableStateOf<List<ShopPromoEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val shopsRes = viewModel.repository.getShops()
        val shops = shopsRes.data.orEmpty()
        val aggregated = mutableListOf<ShopPromoEntry>()
        shops.forEach { shop ->
            val pRes = viewModel.repository.getShopPromotions(shop.id, includeInactive = false)
            if (pRes.success && pRes.data != null) {
                pRes.data.filter { it.isActive }.forEach { promo ->
                    aggregated.add(ShopPromoEntry(shop = shop, promo = promo))
                }
            }
        }
        promos = aggregated
        isLoading = false
    }

    fun applyCoupon() {
        val trimmed = couponCode.trim()
        if (trimmed.isBlank()) {
            viewModel.showToast(strings.checkout.enterPromoFirstToast)
            return
        }
        coroutineScope.launch {
            val matched = promos.firstOrNull { it.promo.code.equals(trimmed, ignoreCase = true) }
            val targetShopId = matched?.shop?.id ?: promos.firstOrNull()?.shop?.id.orEmpty()
            val checkSubtotal = matched?.promo?.minOrderAmount ?: 0.0
            val res = viewModel.repository.validatePromoCode(
                shopId = targetShopId,
                code = trimmed,
                subtotal = maxOf(1.0, checkSubtotal)
            )
            if (res.success && res.data != null) {
                viewModel.activeCheckoutShopPromoCode.value = res.data
                viewModel.showToast(strings.checkout.promoAppliedTemplate.format(res.data.code))
            } else {
                viewModel.showToast(res.message ?: strings.checkout.invalidPromoToast)
            }
        }
    }

    SuqiScreen(
        title = strings.couponsTitle,
        subtitle = "${promos.size}",
        onBackClick = { viewModel.goBack() },
        isOffline = isOffline,
        modifier = modifier
    ) { paddingValues ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = SuqiMaxContentWidth)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SuqiSectionCard(padding = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = strings.promoCodeHint,
                            fontFamily = SuqiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = colors.primaryText
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SuqiTextField(
                            value = couponCode,
                            onValueChange = { couponCode = it },
                            label = strings.promoCodeHint,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "buyer_coupon_code"
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        SuqiButton(
                            text = strings.applyLabel,
                            onClick = { applyCoupon() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            testTag = "buyer_coupon_apply_btn"
                        )
                    }
                }

                if (isLoading) {
                    item {
                        SuqiSkeletonList(count = 2)
                    }
                } else if (promos.isEmpty()) {
                    item {
                        SuqiEmptyState(
                            icon = LucideIcons.TicketPercent,
                            title = strings.couponsTitle,
                            subtitle = p6.couponsEmptySub,
                            testTag = "coupons_empty"
                        )
                    }
                } else {
                    items(promos, key = { "${it.shop.id}_${it.promo.id}" }) { entry ->
                        val promo = entry.promo
                        val discountText = when (promo.discountType.uppercase()) {
                            "PERCENTAGE" -> "${promo.discountValue.toInt()}% OFF"
                            "FREE_DELIVERY" -> strings.phase5.freeDeliveryOption
                            else -> formatEtb(promo.discountValue)
                        }
                        val minText = if (promo.minOrderAmount > 0) {
                            "${entry.shop.name} • ${strings.checkout.minOrderPromoTemplate.format(formatEtb(promo.minOrderAmount))}"
                        } else {
                            entry.shop.name
                        }
                        SuqiCouponTicket(
                            code = promo.code,
                            discountLabel = discountText,
                            title = entry.shop.name,
                            conditions = minText,
                            expiry = promo.validUntil.ifBlank { strings.adminOps.activeStatus },
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Suqi Promo", promo.code))
                                couponCode = promo.code
                                viewModel.showToast(strings.common.copiedToast)
                            },
                            onPrimaryAction = {
                                viewModel.activeCheckoutShopPromoCode.value = promo
                                viewModel.navigate(ScreenDestination.ShopStorefront(entry.shop.id))
                            },
                            statusLabel = if (promo.isActive) strings.adminOps.activeStatus else null,
                            modifier = Modifier.testTag("coupon_ticket_${promo.code}")
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// B-19 (P3): Compare products (backed by SuqiViewModel.compareProducts)
// ==========================================
@Composable
fun BuyerCompareScreen(
    viewModel: SuqiViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalSuqiColors.current
    val strings = suqiStrings()
    val p6 = strings.admin6
    val lang = LocalSuqiLanguage.current
    val isOffline by viewModel.isOffline.collectAsState()
    val compared by viewModel.compareProducts.collectAsState()

    SuqiScreen(
        title = p6.compareTitle,
        subtitle = "${compared.size}",
        onBackClick = { viewModel.goBack() },
        isOffline = isOffline,
        modifier = modifier
    ) { paddingValues ->
        BoxWithConstraints(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (compared.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SuqiEmptyState(
                        icon = LucideIcons.SlidersHorizontal,
                        title = p6.compareTitle,
                        subtitle = p6.compareEmptySub,
                        testTag = "compare_empty"
                    )
                }
            } else {
                val gap = 10.dp
                val sidePadding = 16.dp
                val count = compared.size
                // Equal columns that fill the width when they fit (2 on phones, up to 4 on tablets);
                // otherwise a 150dp minimum with one shared horizontal scroll so every row stays aligned.
                val usable = minOf(maxWidth, SuqiMaxContentWidth) - sidePadding * 2
                val colWidth = maxOf(150.dp, (usable - gap * (count - 1)) / count)

                val cheapest = compared.minOf { it.price }
                val cheapestIdx = if (count > 1 && compared.any { it.price != cheapest }) {
                    compared.indices.filter { compared[it].price == cheapest }.toSet()
                } else emptySet()
                val bestRating = compared.maxOf { it.rating }
                val ratingIdx = if (count > 1 && bestRating > 0.0 && compared.any { it.rating != bestRating }) {
                    compared.indices.filter { compared[it].rating == bestRating }.toSet()
                } else emptySet()
                val specLabels = compared
                    .flatMap { product -> product.details.specifications.map { it.label } }
                    .distinct()
                    .take(8)

                Column(
                    modifier = Modifier
                        .widthIn(max = SuqiMaxContentWidth)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = sidePadding)
                    ) {
                        // Header cards: equal width and equal height.
                        Row(
                            modifier = Modifier.height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            compared.forEach { product ->
                                SuqiSectionCard(
                                    padding = 10.dp,
                                    containerColor = colors.cardBackground,
                                    modifier = Modifier
                                        .width(colWidth)
                                        .fillMaxHeight()
                                        .testTag("compare_card_${product.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = product.shopName,
                                            fontFamily = SuqiFontFamily,
                                            fontSize = 12.sp,
                                            color = colors.secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                                        )
                                        IconButton(
                                            onClick = { viewModel.removeCompareProduct(product.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("compare_remove_${product.id}")
                                        ) {
                                            Icon(
                                                imageVector = LucideIcons.X,
                                                contentDescription = p6.removeFromCompareLabel,
                                                tint = colors.secondaryText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (colors.isDark) colors.secondaryBackground else SuqiImageBackdrop)
                                    ) {
                                        AsyncImage(
                                            model = product.primaryImageUrl,
                                            contentDescription = product.localizedName(lang),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = product.localizedName(lang),
                                        fontFamily = SuqiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = colors.primaryText,
                                        minLines = 2,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        CompareTableRow(p6.comparePriceLabel, compared.map { formatEtb(it.price) }, colWidth, gap, cheapestIdx, emphasize = true)
                        CompareTableRow(
                            p6.compareRatingLabel,
                            compared.map { "${"%.1f".format(it.rating)} (${it.reviewCount})" },
                            colWidth, gap, ratingIdx
                        )
                        CompareTableRow(p6.compareShopLabel, compared.map { it.shopName }, colWidth, gap)
                        CompareTableRow(strings.seller.stockLabel, compared.map { "${it.stockQuantity}" }, colWidth, gap)
                        specLabels.forEach { label ->
                            CompareTableRow(
                                label,
                                compared.map { product ->
                                    product.details.specifications.firstOrNull { it.label == label }
                                        ?.let { product.details.displayValue(it) }
                                        ?.takeIf { it.isNotBlank() } ?: "\u2014"
                                },
                                colWidth, gap
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            compared.forEach { product ->
                                SuqiButton(
                                    text = strings.addToCart,
                                    onClick = { viewModel.quickAddToCart(product) },
                                    modifier = Modifier
                                        .width(colWidth)
                                        .heightIn(min = 48.dp)
                                        .testTag("compare_add_cart_${product.id}"),
                                    isPrimary = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One aligned row of the comparison table: a caption, then one equal-width, equal-height cell per product. */
@Composable
private fun CompareTableRow(
    label: String,
    values: List<String>,
    colWidth: Dp,
    gap: Dp,
    highlight: Set<Int> = emptySet(),
    emphasize: Boolean = false
) {
    val colors = LocalSuqiColors.current
    Column(modifier = Modifier.padding(top = 14.dp)) {
        Text(
            text = label,
            fontFamily = SuqiFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = colors.secondaryText,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            values.forEachIndexed { index, value ->
                val isBest = index in highlight
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .width(colWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isBest) SuqiSuccess.copy(alpha = 0.14f) else colors.secondaryBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = value,
                        fontFamily = SuqiFontFamily,
                        fontWeight = if (emphasize || isBest) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = if (emphasize) 15.sp else 13.sp,
                        color = if (isBest) SuqiSuccess else colors.primaryText
                    )
                }
            }
        }
    }
}
