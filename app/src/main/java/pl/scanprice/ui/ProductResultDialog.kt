package pl.scanprice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pl.scanprice.RateState
import pl.scanprice.currency.MoneyFormatter
import pl.scanprice.model.ScannedProduct
import pl.scanprice.ui.theme.Gold
import pl.scanprice.ui.theme.Mint
import pl.scanprice.ui.theme.Muted

@Composable
fun ProductResultDialog(
    product: ScannedProduct,
    rateState: RateState,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 22.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rozpoznany produkt",
                        style = MaterialTheme.typography.labelLarge,
                        color = Muted,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color.White.copy(alpha = 0.08f), CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Zamknij",
                            tint = Color.White,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = product.name ?: "Nie udało się odczytać nazwy",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )

                if (product.quantity != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Gramatura: ${product.quantity}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Muted,
                    )
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(Modifier.height(16.dp))

                PriceBlock(
                    label = "Cena oryginalna (EUR)",
                    value = MoneyFormatter.eur(product.priceEur),
                    caption = "Odczyt OCR: ${product.rawPriceText}",
                    valueColor = Gold,
                )

                Spacer(Modifier.height(18.dp))

                when (rateState) {
                    RateState.Loading -> PriceBlock(
                        label = "Cena w złotych",
                        value = "Pobieranie kursu…",
                        caption = "Kurs NBP jest właśnie ściągany",
                        valueColor = Mint,
                    )
                    is RateState.Ready -> PriceBlock(
                        label = "Cena w złotych",
                        value = MoneyFormatter.pln(
                            MoneyFormatter.toPln(product.priceEur, rateState.rate.plnPerEur),
                        ),
                        caption = "Kurs NBP z ${MoneyFormatter.date(rateState.rate.effectiveDate)} · ${MoneyFormatter.rate(rateState.rate.plnPerEur)}",
                        valueColor = Mint,
                    )
                    is RateState.Error -> PriceBlock(
                        label = "Cena w złotych",
                        value = "Brak kursu",
                        caption = rateState.message,
                        valueColor = Color(0xFFFF8A8A),
                    )
                }

                if (product.labelLines.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Tekst z etykiety",
                        style = MaterialTheme.typography.labelLarge,
                        color = Muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = product.labelLines.joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceBlock(
    label: String,
    value: String,
    caption: String,
    valueColor: Color,
) {
    Text(
        text = label.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = Muted,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = valueColor,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = caption,
        style = MaterialTheme.typography.bodyLarge,
        color = Muted,
    )
}
