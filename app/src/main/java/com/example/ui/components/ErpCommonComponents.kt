package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AppLanguage
import com.example.domain.MoneyUtils
import com.example.ui.state.ChartBucket
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily

@Composable
fun CompactSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    contentDescription: String = "Search",
    testTag: String? = null
) {
    val active = value.isNotBlank()
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (active) 1.3.dp else 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(38.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (active) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tag: String? = null,
    onClick: () -> Unit = {}
) {
    Card(
        modifier = modifier
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.13f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

fun statusColorFor(status: String): Color = when (status.uppercase()) {
    "INVOICED", "PAID", "POSTED", "BILLED", "RECEIVED", "ACTIVE", "APPROVED" -> EmeraldSuccess
    "RETURNED", "CANCELLED", "REJECTED", "INACTIVE" -> CrimsonAlert
    "DRAFT", "CONFIRMED", "DELIVERED", "PARTIAL_DELIVERED", "PARTIAL_RECEIVED", "PARTIAL_PAID", "SUBMITTED", "UNPAID", "REVERSED" -> AmberWarning
    else -> Color(0xFF1D56C6)
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SalesTrendLineChart(
    buckets: List<ChartBucket>,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillTop = lineColor.copy(alpha = 0.25f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        if (buckets.isEmpty() || buckets.all { it.primaryValue == 0L }) {
            Text(
                text = "Complete a POS sale or invoice to plot daily sales trends.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 18.dp)
            )
        } else {
            val maxVal = maxOf(1L, buckets.maxOf { it.primaryValue })
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .padding(top = 8.dp, bottom = 4.dp)
            ) {
                val w = size.width
                val h = size.height
                val stepX = if (buckets.size > 1) w / (buckets.size - 1) else w

                // Grid lines
                for (i in 0..3) {
                    val y = h * i / 3f
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }

                val points = buckets.mapIndexed { idx, b ->
                    val x = idx * stepX
                    val ratio = b.primaryValue.toFloat() / maxVal.toFloat()
                    val y = h - (ratio * (h - 16f)) - 8f
                    Offset(x, y)
                }

                val fillPath = Path().apply {
                    moveTo(points.first().x, h)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(fillTop, Color.Transparent))
                )

                val strokePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )

                points.forEach { pt ->
                    drawCircle(Color.White, radius = 8f, center = pt)
                    drawCircle(lineColor, radius = 5f, center = pt)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                buckets.forEach { b ->
                    Text(
                        text = b.label.take(6),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Peak: ${MoneyUtils.formatBdt(maxVal, language)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun PurchaseVsSalesBarChart(
    buckets: List<ChartBucket>,
    modifier: Modifier = Modifier
) {
    val salesColor = EmeraldSuccess
    val purchaseColor = MaterialTheme.colorScheme.primary
    val maxVal = maxOf(1L, buckets.maxOfOrNull { maxOf(it.primaryValue, it.secondaryValue) } ?: 1L)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(salesColor))
                Spacer(Modifier.width(6.dp))
                Text("Sales", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(purchaseColor))
                Spacer(Modifier.width(6.dp))
                Text("Purchase", style = MaterialTheme.typography.labelSmall)
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val groupW = size.width / maxOf(1, buckets.size)
            val barW = (groupW * 0.30f).coerceAtMost(24f)
            buckets.forEachIndexed { idx, b ->
                val baseX = idx * groupW + (groupW - barW * 2 - 4f) / 2f
                val sH = (b.primaryValue.toFloat() / maxVal.toFloat()) * (size.height - 8f)
                val pH = (b.secondaryValue.toFloat() / maxVal.toFloat()) * (size.height - 8f)
                drawRoundRect(
                    color = salesColor,
                    topLeft = Offset(baseX, size.height - maxOf(4f, sH)),
                    size = Size(barW, maxOf(4f, sH)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = purchaseColor,
                    topLeft = Offset(baseX + barW + 4f, size.height - maxOf(4f, pH)),
                    size = Size(barW, maxOf(4f, pH)),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            buckets.forEach { b ->
                Text(
                    text = b.label.take(6),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

data class PartialFulfillmentItem(
    val lineIndex: Int,
    val productName: String,
    val orderedQty: Long,
    val alreadyDoneQty: Long,
    val availableAtLocation: Long? = null
) {
    val remainingQty: Long get() = maxOf(0L, orderedQty - alreadyDoneQty)
}

@Composable
fun PartialFulfillmentDialog(
    title: String,
    subtitle: String,
    actionLabel: String,
    doneVerb: String, // e.g. "Delivered" or "Received"
    items: List<PartialFulfillmentItem>,
    onDismiss: () -> Unit,
    onConfirm: (Map<Int, Long>) -> Unit
) {
    val qtyMap = remember(items) {
        mutableStateMapOf<Int, Long>().apply {
            items.forEach { item ->
                put(item.lineIndex, 0L)
            }
        }
    }

    val totalSelected = qtyMap.values.sum()
    val totalRemaining = items.sumOf { it.remainingQty }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Quick Fill Helpers
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = totalSelected > 0L && totalSelected == totalRemaining,
                        onClick = {
                            items.forEach { item ->
                                val cap = item.availableAtLocation?.let { minOf(item.remainingQty, maxOf(0L, it)) } ?: item.remainingQty
                                qtyMap[item.lineIndex] = cap
                            }
                        },
                        label = { Text("Fill Remaining") },
                        modifier = Modifier.testTag("partial_fill_all_chip")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            items.forEach { item ->
                                val half = if (item.remainingQty > 0L) maxOf(1L, item.remainingQty / 2L) else 0L
                                val cap = item.availableAtLocation?.let { minOf(half, maxOf(0L, it)) } ?: half
                                qtyMap[item.lineIndex] = cap
                            }
                        },
                        label = { Text("50%") },
                        modifier = Modifier.testTag("partial_fill_half_chip")
                    )
                    FilterChip(
                        selected = totalSelected == 0L,
                        onClick = {
                            items.forEach { item -> qtyMap[item.lineIndex] = 0L }
                        },
                        label = { Text("Clear") },
                        modifier = Modifier.testTag("partial_clear_chip")
                    )
                }

                HorizontalDivider()

                items.forEach { item ->
                    val rem = item.remainingQty
                    val selectedQty = qtyMap[item.lineIndex] ?: 0L
                    val isChecked = selectedQty > 0L
                    val exceedsStock = item.availableAtLocation != null && selectedQty > item.availableAtLocation

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = rem > 0L,
                                    onCheckedChange = { checked ->
                                        qtyMap[item.lineIndex] = if (checked) {
                                            item.availableAtLocation?.let { minOf(rem, maxOf(0L, it)) } ?: rem
                                        } else {
                                            0L
                                        }
                                    },
                                    modifier = Modifier.testTag("partial_line_checkbox_${item.lineIndex}")
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.productName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Ordered: ${item.orderedQty} • $doneVerb: ${item.alreadyDoneQty} • Remaining: $rem",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.availableAtLocation != null) {
                                        Text(
                                            text = "Available at Location: ${item.availableAtLocation}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = if (exceedsStock || item.availableAtLocation <= 0L) CrimsonAlert else EmeraldSuccess
                                        )
                                    }
                                }
                            }

                            if (rem > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { qtyMap[item.lineIndex] = maxOf(0L, selectedQty - 1L) },
                                        enabled = selectedQty > 0L,
                                        modifier = Modifier.size(40.dp).testTag("partial_dec_${item.lineIndex}")
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity")
                                    }
                                    OutlinedTextField(
                                        value = if (selectedQty == 0L) "" else selectedQty.toString(),
                                        onValueChange = { raw ->
                                            val digits = raw.filter { it.isDigit() }
                                            val parsed = digits.toLongOrNull() ?: 0L
                                            qtyMap[item.lineIndex] = parsed.coerceIn(0L, rem)
                                        },
                                        placeholder = { Text("0") },
                                        label = { Text("Qty (Max $rem)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("partial_qty_input_${item.lineIndex}")
                                    )
                                    IconButton(
                                        onClick = { qtyMap[item.lineIndex] = minOf(rem, selectedQty + 1L) },
                                        enabled = selectedQty < rem,
                                        modifier = Modifier.size(40.dp).testTag("partial_inc_${item.lineIndex}")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "Increase quantity")
                                    }
                                }
                                if (exceedsStock) {
                                    Text(
                                        text = "Requested qty ($selectedQty) exceeds available location stock (${item.availableAtLocation}).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonAlert
                                    )
                                }
                            } else {
                                StatusPill("Fully $doneVerb", EmeraldSuccess)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = totalSelected > 0L,
                onClick = { onConfirm(qtyMap.filterValues { it > 0L }) },
                modifier = Modifier.testTag("confirm_partial_fulfillment_button")
            ) {
                Text("$actionLabel ($totalSelected)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

data class PartnerOption(
    val id: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val duePaisa: Long = 0L
)

@Composable
fun PartnerSearchSelectBox(
    partyLabel: String, // "Customer" or "Vendor"
    selectedId: String,
    selectedName: String,
    options: List<PartnerOption>,
    onSelect: (PartnerOption) -> Unit,
    onRequestAddNew: (prefillName: String) -> Unit,
    testTagPrefix: String
) {
    var showPickerDialog by remember { mutableStateOf(false) }
    val selectedOption = remember(options, selectedId) { options.firstOrNull { it.id == selectedId } }
    val hasSelection = selectedId.isNotBlank() && selectedName.isNotBlank()

    Surface(
        color = if (hasSelection) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showPickerDialog = true }
            .testTag("${testTagPrefix}_partner_select_box")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (hasSelection) Icons.Filled.CheckCircle else Icons.Filled.Person,
                    contentDescription = null,
                    tint = if (hasSelection) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (hasSelection) partyLabel else "Select $partyLabel *",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (hasSelection) selectedName else "Select $partyLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (hasSelection) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (hasSelection) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasSelection) {
                        val sub = buildString {
                            val opt = selectedOption
                            if (opt != null && opt.phone.isNotBlank()) append(opt.phone)
                            if (opt != null && opt.duePaisa > 0L) {
                                if (isNotEmpty()) append(" • ")
                                append("Due: ${MoneyUtils.formatBdt(opt.duePaisa)}")
                            }
                        }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Select $partyLabel",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }

    if (showPickerDialog) {
        var searchQuery by remember { mutableStateOf("") }
        val filtered = remember(options, searchQuery) {
            if (searchQuery.isBlank()) options
            else options.filter { p ->
                p.name.contains(searchQuery, ignoreCase = true) ||
                    p.phone.contains(searchQuery, ignoreCase = true) ||
                    p.address.contains(searchQuery, ignoreCase = true)
            }
        }

        AlertDialog(
            onDismissRequest = { showPickerDialog = false },
            title = { Text("Search & Select $partyLabel") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search $partyLabel (name / phone)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_partner_search_input")
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "No $partyLabel found matching \"$searchQuery\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filtered.forEach { partner ->
                                val isSelected = partner.id == selectedId
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) EmeraldSuccess.copy(alpha = 0.10f)
                                        else MaterialTheme.colorScheme.surface
                                    ),
                                    border = CardDefaults.outlinedCardBorder(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelect(partner)
                                            showPickerDialog = false
                                        }
                                        .testTag("${testTagPrefix}_partner_option_${partner.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = partner.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val meta = listOfNotNull(
                                                partner.phone.takeIf { it.isNotBlank() },
                                                partner.address.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (partner.duePaisa > 0L) {
                                                Text(
                                                    text = "Balance Due: ${MoneyUtils.formatBdt(partner.duePaisa)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                    color = CrimsonAlert
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            StatusPill("Selected", EmeraldSuccess)
                                        } else {
                                            TextButton(
                                                onClick = {
                                                    onSelect(partner)
                                                    showPickerDialog = false
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Select", fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    OutlinedButton(
                        onClick = {
                            val prefill = searchQuery.trim()
                            showPickerDialog = false
                            onRequestAddNew(prefill)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_picker_add_new_button")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (searchQuery.isNotBlank()) "Create New $partyLabel \"${searchQuery.trim()}\""
                            else "Create New $partyLabel"
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickerDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun QuickAddContactDialog(
    partyLabel: String, // "Customer" or "Vendor"
    initialName: String = "",
    onDismiss: () -> Unit,
    onSave: (name: String, mobile: String, address: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New $partyLabel") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("$partyLabel Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_${partyLabel.lowercase()}_name_input")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_${partyLabel.lowercase()}_phone_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(name.trim(), mobile.trim(), address.trim())
                },
                modifier = Modifier.testTag("confirm_quick_add_${partyLabel.lowercase()}_button")
            ) {
                Text("Save $partyLabel")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

data class OrderProductOption(
    val id: String,
    val name: String,
    val sku: String,
    val barcode: String,
    val unit: String,
    val stockAtLocation: Long,
    val totalStock: Long,
    val defaultPricePaisa: Long
)

@Composable
fun SelectProductForOrderDialog(
    title: String,
    priceLabel: String, // e.g. "Unit Cost (৳)" or "Unit Price (৳)"
    locationName: String,
    products: List<OrderProductOption>,
    initialProduct: OrderProductOption? = null,
    initialQty: Long = 1L,
    initialPricePaisa: Long? = null,
    confirmLabel: String = "Add Product",
    onDismiss: () -> Unit,
    onConfirm: (product: OrderProductOption, qty: Long, unitPricePaisa: Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var pickedProduct by remember(initialProduct) { mutableStateOf(initialProduct) }
    var qtyText by remember(initialProduct, initialQty) { mutableStateOf(initialQty.coerceAtLeast(1L).toString()) }
    var priceText by remember(initialProduct, initialPricePaisa) {
        val startPrice = initialPricePaisa ?: initialProduct?.defaultPricePaisa ?: 0L
        mutableStateOf(if (startPrice > 0L) MoneyUtils.paisaToEditableBdt(startPrice) else "")
    }

    val filteredProducts = remember(products, searchQuery) {
        if (searchQuery.isBlank()) products
        else products.filter { p ->
            p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                p.barcode.contains(searchQuery, ignoreCase = true)
        }
    }

    val parsedQty = (qtyText.toLongOrNull() ?: 0L).coerceAtLeast(0L)
    val parsedPricePaisa = MoneyUtils.bdtToPaisa(priceText)
    val lineTotalPaisa = if (parsedQty > 0L && parsedPricePaisa >= 0L) {
        MoneyUtils.computeLineSubtotalPaisa(parsedQty, parsedPricePaisa)
    } else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (pickedProduct == null) title else "Set Quantity & Price")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val activeProd = pickedProduct
                if (activeProd == null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search product (name / SKU / barcode)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("order_product_search_input")
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 330.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (filteredProducts.isEmpty()) {
                            Text(
                                text = "No matching products found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            filteredProducts.forEach { prod ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = CardDefaults.outlinedCardBorder(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pickedProduct = prod
                                            qtyText = "1"
                                            priceText = MoneyUtils.paisaToEditableBdt(prod.defaultPricePaisa)
                                        }
                                        .testTag("pick_product_${prod.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = prod.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$locationName: ${prod.stockAtLocation} ${prod.unit} (All: ${prod.totalStock})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (prod.stockAtLocation <= 0L) CrimsonAlert else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = MoneyUtils.formatBdt(prod.defaultPricePaisa),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Select",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldSuccess,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Step 2: Selected Product Summary + Friendly Qty Stepper + Editable Unit Price
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(12.dp),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(activeProd.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "$locationName: ${activeProd.stockAtLocation} ${activeProd.unit} • Default: ${MoneyUtils.formatBdt(activeProd.defaultPricePaisa)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (initialProduct == null) {
                                TextButton(
                                    onClick = { pickedProduct = null },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text("Change") }
                            }
                        }
                    }

                    // Quantity Stepper + Direct Entry
                    Text("Quantity (${activeProd.unit})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = (parsedQty - 1L).coerceAtLeast(1L)
                                qtyText = next.toString()
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp).testTag("order_item_qty_minus")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease Qty", modifier = Modifier.size(18.dp))
                        }
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { raw -> qtyText = raw.filter { it.isDigit() }.take(7) },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("order_item_qty_input")
                        )
                        OutlinedButton(
                            onClick = {
                                val next = (parsedQty + 1L).coerceAtLeast(1L)
                                qtyText = next.toString()
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp).testTag("order_item_qty_plus")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase Qty", modifier = Modifier.size(18.dp))
                        }
                    }

                    // Editable Unit Price
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(priceLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("order_item_price_input")
                    )

                    // Live Line Total
                    Surface(
                        color = EmeraldSuccess.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Line Total", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = MoneyUtils.formatBdt(lineTotalPaisa),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = EmeraldSuccess
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val currentPicked = pickedProduct
            if (currentPicked != null) {
                Button(
                    enabled = parsedQty > 0L && parsedPricePaisa >= 0L,
                    onClick = {
                        onConfirm(currentPicked, parsedQty, parsedPricePaisa)
                    },
                    modifier = Modifier.testTag("confirm_order_product_button")
                ) {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Builds dropdown options ("ALL" -> "All Users" + distinct sorted non-blank user names)
 * from record `lastUpdatedBy` values combined with shop staff names and active user name.
 */
fun collectUpdatedByOptions(
    recordValues: List<String>,
    staffNames: List<String> = emptyList(),
    activeUserName: String = ""
): List<Pair<String, String>> {
    val names = linkedSetOf<String>()
    recordValues.forEach { v -> val t = v.trim(); if (t.isNotBlank()) names.add(t) }
    staffNames.forEach { v -> val t = v.trim(); if (t.isNotBlank()) names.add(t) }
    if (activeUserName.isNotBlank()) names.add(activeUserName.trim())
    val sorted = names.sortedBy { it.lowercase() }.map { it to it }
    return listOf("ALL" to "All Users") + sorted
}

/**
 * Matches a record's `lastUpdatedBy` field against a selected filter value ("ALL" or user name).
 */
fun matchesUpdatedBy(recordUpdatedBy: String, selectedFilter: String): Boolean {
    if (selectedFilter == "ALL" || selectedFilter.isBlank()) return true
    return recordUpdatedBy.trim().equals(selectedFilter.trim(), ignoreCase = true)
}

/**
 * Compact pill displaying who last created or updated a record.
 */
@Composable
fun LastUpdatedByTag(
    updatedBy: String,
    modifier: Modifier = Modifier
) {
    val label = updatedBy.trim()
    if (label.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = "Last updated by",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Last updated by: $label",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


